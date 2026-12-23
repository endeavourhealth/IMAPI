package org.endeavourhealth.imapi.transforms.imqtosql

import org.endeavourhealth.imapi.errorhandling.SQLConversionException
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.sql.MySQLJoin
import org.endeavourhealth.imapi.model.sql.MySQLNotExistsWhere
import org.endeavourhealth.imapi.model.sql.MySQLPropertyValueWhere
import org.endeavourhealth.imapi.model.sql.MySQLQuery
import org.endeavourhealth.imapi.model.sql.MySQLSelect
import org.endeavourhealth.imapi.model.sql.MySQLWhere
import org.endeavourhealth.imapi.model.sql.MySQLWith
import org.endeavourhealth.imapi.model.sql.Table
import org.endeavourhealth.imapi.model.sql.qualifyField

/**
 * Compiles the IMQ match tree (and/or/is/notExists groups and individual matches) into an ordered list of CTEs.
 */
internal class MatchTreeCompiler(
  private val ctx: ConversionContext,
  private val selectCompiler: SelectClauseCompiler,
  private val whereCompiler: WhereClauseCompiler,
  private val pathJoinBuilder: PathJoinBuilder,
) {
  private val queryTypeOfTable: Table get() = ctx.queryTypeOfTable
  private val aliases: AliasAllocator get() = ctx.aliases
  private val keepAsMap: MutableMap<String, MySQLWith> get() = ctx.keepAsMap

  private fun getTableFromTypeAndProperty(typeIri: String?, propertyIri: String?): Table =
    ctx.getTable(typeIri, propertyIri)

  private val carryPropertiesStack = ArrayDeque<List<String>>()

  fun getIsWith(match: Query, mySqlQuery: MySQLQuery): MySQLWith {
    val isA = match.`is`
    val isAlias = aliases.useAs(requireAs(match))
    val cohortTable = getTableFromTypeAndProperty(COHORT_DATA_MODEL_IRI, null)
    cohortTable.table = COHORT_RESULTS_TABLE
    val resultIdWhere = MySQLPropertyValueWhere(QUERY_RESULT_ID_FIELD, "=", SqlLiteralUtils.queryResultIdToken(isA.iri), null, null)

    // the first step filters the cohort results directly; later steps join them to the previous step
    val joins = mutableListOf<MySQLJoin>()
    val wheres = mutableListOf<MySQLWhere>()
    if (mySqlQuery.withs.isEmpty()) {
      wheres.add(resultIdWhere)
    } else {
      val lastWith = mySqlQuery.withs.lastIncluded()
      val fk = lastWith.entityKeyField
        ?: if (cohortTable.table == lastWith.table.table) lastWith.table.primaryKey
        else lastWith.table.foreignKeyTo(cohortTable).first
      val joinWheres = mutableListOf<MySQLWhere>(resultIdWhere)
      if (isA.isExclude) joinWheres.add(MySQLPropertyValueWhere(ENTITY_ID_FIELD, "IS", "NULL", null, null))
      joins.add(
        MySQLJoin(
          "JOIN",
          tableFrom = COHORT_RESULTS_TABLE,
          tableTo = lastWith.alias,
          fromProperty = ENTITY_ID_FIELD,
          toProperty = fk,
          wheres = joinWheres
        )
      )
    }

    return MySQLWith(
      table = cohortTable,
      alias = isAlias,
      selects = mutableListOf(MySQLSelect("${cohortTable.table}.$ENTITY_ID_FIELD")),
      joins = joins,
      exclude = isA.isExclude,
      wheres = wheres,
      entityKeyField = ENTITY_ID_FIELD,
      isCohortRef = true
    )
  }

  fun addMatchWithsRecursively(
    currentMatch: Query,
    mySqlQuery: MySQLQuery,
  ) {
    if (currentMatch.notExists() && (currentMatch.and != null || currentMatch.or != null || currentMatch.`is` != null)) {
      addNotExistsGroup(currentMatch, mySqlQuery)
      return
    }
    addGroupBody(currentMatch, mySqlQuery)
  }

  private fun addGroupBody(currentMatch: Query, mySqlQuery: MySQLQuery) {
    if (currentMatch.`is` != null) mySqlQuery.withs.add(getIsWith(currentMatch, mySqlQuery))
    if (currentMatch.and != null) addAnds(currentMatch, mySqlQuery)
    if (currentMatch.or != null) addOrs(currentMatch, mySqlQuery)
  }

  private fun addNotExistsGroup(group: Query, mySqlQuery: MySQLQuery) {
    val previous = mySqlQuery.withs.lastOrNull()
      ?: throw SQLConversionException("notExists on a group needs a preceding match to exclude from")
    val groupAs = group.`as`
    if (group.`is` != null && group.and == null && group.or == null && !group.`is`.isExclude) {
      mySqlQuery.withs.add(getCohortAntiJoinWith(requireAs(group), previous, group.`is`.iri))
      return
    }
    val withCount = mySqlQuery.withs.size
    addGroupBody(group, mySqlQuery)
    if (mySqlQuery.withs.size == withCount) {
      throw SQLConversionException("notExists group produced no match to exclude")
    }
    mySqlQuery.withs.add(getAntiJoinWith(groupAs, previous, mySqlQuery.withs.last()))
  }

  /**
   * Excludes a cohort by testing dataset.cohort_results directly, rather than through a CTE joined back to
   * [previous]: MySQL's TempTable engine can fail ("Table '#sql...' doesn't exist") when a materialised CTE is
   * referenced both by the outer query and by a CTE inside its NOT EXISTS.
   */
  private fun getCohortAntiJoinWith(matchAs: String, previous: MySQLWith, cohortIri: String): MySQLWith {
    val previousKey = getLastCteEntityKeyField(previous, queryTypeOfTable)
      ?: throw SQLConversionException("No entity key to exclude cohort $cohortIri from ${previous.alias}")
    return MySQLWith(
      table = previous.table,
      alias = aliases.useAs(matchAs),
      selects = mutableListOf(MySQLSelect("${previous.alias}.*")),
      wheres = mutableListOf(
        MySQLNotExistsWhere(
          outerTable = previous.alias,
          outerKey = previousKey,
          innerTable = COHORT_RESULTS_TABLE,
          innerKey = ENTITY_ID_FIELD,
          innerWheres = listOf(MySQLPropertyValueWhere(QUERY_RESULT_ID_FIELD, "=", SqlLiteralUtils.queryResultIdToken(cohortIri), table = null))
        )
      ),
      fromAlias = previous.alias,
      entityKeyField = previousKey,
      isCarrierAliased = previous.isCarrierAliased,
      distinct = false // a subset of the previous step's rows
    )
  }

  private fun getAntiJoinWith(groupAs: String?, previous: MySQLWith, excluded: MySQLWith): MySQLWith {
    val previousKey = getLastCteEntityKeyField(previous, queryTypeOfTable)
    val excludedKey = getLastCteEntityKeyField(excluded, queryTypeOfTable)
    if (previousKey == null || excludedKey == null) {
      throw SQLConversionException("No entity key to exclude ${excluded.alias} from ${previous.alias}")
    }
    return MySQLWith(
      table = previous.table,
      alias = aliases.nextCteAlias(groupAs ?: "not_exists"),
      selects = mutableListOf(MySQLSelect("${previous.alias}.*")),
      wheres = mutableListOf(
        MySQLNotExistsWhere(
          outerTable = previous.alias,
          outerKey = previousKey,
          innerTable = excluded.alias,
          innerKey = excludedKey
        )
      ),
      fromAlias = previous.alias,
      entityKeyField = previousKey,
      isCarrierAliased = previous.isCarrierAliased,
      distinct = false // a subset of the previous step's rows
    )
  }

  private fun addAnds(currentMatch: Query, mySqlQuery: MySQLQuery) {
    for (match in currentMatch.and) {
      addMatchWithsRecursively(match, mySqlQuery)
      if (match.and == null && match.or == null && match.`is` == null) {
        addChainedWiths(match, mySqlQuery)
      }
    }
  }

  /**
   * Adds [match]'s step, then one step for each `then` in its chain, each filtering the rows of the step before it.
   * The logical view moves a `then` inside an and/or into its own sibling match, but leaves one on a match that is not
   * in such a list (e.g. a report column group: "latest BMI, then it is in the last 15 months").
   */
  fun addChainedWiths(match: Query, mySqlQuery: MySQLQuery) {
    mySqlQuery.withs.add(buildChainedWith(match, mySqlQuery))
    var current = match
    while (current.then != null) {
      val then = current.then
      if (current.notExists()) {
        throw SQLConversionException("A notExists match with 'then' must be flattened by the logic optimiser: ${current.`as`}")
      }
      if (then.and != null || then.or != null || then.`is` != null) {
        throw SQLConversionException("A 'then' with and/or/is is not supported: ${then.`as`}")
      }
      // a then refines the rows of the match it follows
      if (then.from == null && then.typeOf == null) then.setFrom(requireAs(current))
      mySqlQuery.withs.add(buildChainedWith(then, mySqlQuery))
      current = then
    }
  }

  /** One branch of an `or` group: its final CTE, and whether the branch's own CTEs were already added to the query. */
  private class OrBranch(val with: MySQLWith, val emitted: Boolean)

  private fun addOrs(currentMatch: Query, mySqlQuery: MySQLQuery) {
    val branches = mutableListOf<OrBranch>()
    // every branch starts from the query as it was before the group, not from its sibling branches
    val startNodes = HashMap(mySqlQuery.nodeToTableMap)
    val startWith = mySqlQuery.withs.lastOrNull()
    val startCount = if (startWith != null) 1 else 0

    val explicitCarryProperties = getGroupCarryProperties(currentMatch)
    if (explicitCarryProperties.isNotEmpty()) carryPropertiesStack.addLast(explicitCarryProperties)
    try {
      for (match in currentMatch.or) {
        val branchQuery = MySQLQuery()
        branchQuery.nodeToTableMap.putAll(startNodes)
        if (startWith != null) branchQuery.withs.add(startWith)
        addMatchWithsRecursively(match, branchQuery)

        var emitted = false
        if (match.and == null && match.or == null && match.`is` == null) {
          // the logical view wraps a branch's `then` in an and-group; a bare one here would be silently dropped
          if (match.then != null) throw SQLConversionException("An 'or' branch with 'then' must be flattened by the logic optimiser: ${match.`as`}")
          branchQuery.withs.add(buildChainedWith(match, branchQuery))
        } else {
          val newWiths = branchQuery.withs.drop(startCount)
          mySqlQuery.withs.addAll(newWiths)
          emitted = newWiths.isNotEmpty()
        }

        branches.add(OrBranch(branchQuery.withs.last(), emitted))
        mySqlQuery.nodeToTableMap.putAll(branchQuery.nodeToTableMap)
      }
    } finally {
      if (explicitCarryProperties.isNotEmpty()) carryPropertiesStack.removeLast()
    }

    val branchWiths = branches.map { it.with }
    val carryAliases = linkedSetOf<String>()
    explicitCarryProperties.forEach { carryAliases.add(it.substringAfterLast('#')) }
    branchWiths.forEach { carryAliases.addAll(getAvailableAliases(it)) }

    val orWiths = branches.map { branch ->
      if (branch.emitted) selectFromEmittedWith(branch.with, carryAliases.toList())
      else normaliseForUnion(branch.with, carryAliases.toList())
    }.toMutableList()

    if (orWiths.size == 1 && currentMatch.orderBy == null) {
      currentMatch.`as`?.let { keepAsMap[it] = branchWiths.first() }
      return
    }

    val unionWith = if (orWiths.size == 1) orWiths.first() else MySQLWith(
      alias = currentMatch.`as`?.let { aliases.useAs(it) } ?: aliases.ensureUniqueAlias("union_${mySqlQuery.withs.size}"),
      table = orWiths.first().table,
      unionWiths = orWiths,
      entityKeyField = orWiths.first().entityKeyField
    )

    val finalWith = if (currentMatch.orderBy != null) wrapGroupOrderBy(unionWith, currentMatch) else unionWith
    finalWith.isCarrierAliased = true
    mySqlQuery.withs.add(finalWith)
    currentMatch.`as`?.let { keepAsMap[it] = finalWith }
  }

  private fun getMySQLWithFromMatch(match: Query, mySQLQuery: MySQLQuery): MySQLWith {
    var with = MySQLWith()
    val isReferencedElsewhere = match.`as` != null

    if (match.typeOf?.iri != null) {
      with.table = getTableFromTypeAndProperty(match.typeOf.iri, null)
    } else if (match.from != null) {
      // `from` names an earlier step: filter that step's rows (its CTE), not the base table the step was built on,
      // otherwise e.g. "latest HYP/HYPRES code, then that code is HYP" becomes "has any HYP code"
      val keptWith = keepAsMap[match.from]
      with.table = keptWith?.let { it.table.copy(table = it.alias.trim('`')) }
        ?: mySQLQuery.nodeToTableMap[match.from]
          ?: throw SQLConversionException("Table not found: ${match.from}")
      with.isCarrierAliased = keptWith?.isCarrierAliased ?: false
    } else {
      with.table = queryTypeOfTable
    }

    if (match.path != null) pathJoinBuilder.addPathTableAndJoins(match.path, mySQLQuery.nodeToTableMap, with, addJoins = true)
    if (match.`as` != null) mySQLQuery.nodeToTableMap[match.`as`] = with.table
    with.alias = aliases.useAs(requireAs(match))

    if (match.where != null) {
      whereCompiler.addWheresRecursively(
        where = match.where,
        with = with,
        variableToTableMap = mySQLQuery.nodeToTableMap,
        parentWhere = null,
        bool = null
      )
    }

    addSelects(match, mySQLQuery, with, isReferencedElsewhere)

    if (match.orderBy != null) {
      addOrderByFunctionalJoins(match, with)
      with = getOrderByWith(with, match, mySQLQuery, queryTypeOfTable)
    }
    match.`as`?.let { keepAsMap[it] = with }
    return with
  }

  private fun getJoinBetweenWiths(fromWith: MySQLWith, toWith: MySQLWith): MySQLJoin {
    val (fk, pk) =
      if (fromWith.table.dataModel == toWith.table.dataModel) {
        val key = fromWith.table.foreignKeyTo(queryTypeOfTable).first ?: fromWith.table.primaryKey
        key to key
      } else {
        fromWith.table.foreignKeyTo(toWith.table)
      }

    if (fk == null || pk == null) {
      throw SQLConversionException(
        "No relationship between ${fromWith.table.table} and ${toWith.table.table}"
      )
    }

    val actualPk = toWith.entityKeyField ?: pk
    val join = MySQLJoin(
      join = if (toWith.exclude) "LEFT JOIN" else "JOIN",
      tableFrom = fromWith.table.alias ?: fromWith.table.table,
      tableTo = toWith.table.table,
      tableToAlias = toWith.alias,
      fromProperty = fk,
      toProperty = actualPk,
      reference = true
    )
    if (toWith.exclude) join.wheres.add(MySQLPropertyValueWhere("${toWith.alias}.$actualPk", "IS", "NULL"))
    return join
  }

  private fun buildChainedWith(match: Query, mySqlQuery: MySQLQuery): MySQLWith {
    val with = getMySQLWithFromMatch(match, mySqlQuery)
    if (match.orderBy != null || mySqlQuery.withs.isEmpty()) return with
    if (isFromNamedStep(match)) return with
    val previous = mySqlQuery.withs.last()
    return if (match.notExists()) {
      wrapNotExistsMatch(with, previous)
    } else {
      with.joins.add(getJoinBetweenWiths(with, previous))
      with
    }
  }

  /** A match reading `from` an earlier step's CTE already holds only that step's rows, so it is not joined to the previous step. */
  private fun isFromNamedStep(match: Query): Boolean {
    val from = match.from ?: return false
    return keepAsMap.containsKey(from)
  }

  private fun wrapNotExistsMatch(with: MySQLWith, previous: MySQLWith): MySQLWith {
    val (fk, _) = resolveForeignKeyByDataModel(with.table, queryTypeOfTable)
    val (resolvedFkLast, pkLast) = resolveForeignKeyByDataModel(previous.table, queryTypeOfTable)
    val fkLast = previous.entityKeyField ?: resolvedFkLast

    if (fk == null || fkLast == null || pkLast == null) {
      throw SQLConversionException(
        "No relationship between ${with.table.table} and ${previous.table.table}"
      )
    }

    with.joins.add(
      MySQLJoin(
        join = "JOIN",
        tableFrom = with.table.alias ?: with.table.table,
        tableTo = previous.alias,
        tableToAlias = previous.alias,
        fromProperty = fk,
        toProperty = fkLast,
        reference = true
      )
    )

    // the inner rows are only tested for a match, and the outer keeps each previous row with none, so neither
    // layer needs DISTINCT
    with.distinct = false
    val wrapped = MySQLWith(
      table = with.table,
      alias = with.alias,
      selects = mutableListOf(MySQLSelect(carrySelectFrom(previous))),
      subQuery = with,
      entityKeyField = carryEntityKeyFrom(previous),
      distinct = false,
      materializeSubquery = true
    )

    wrapped.joins.add(rightJoinSubqueryTo(previous, fk, fkLast))
    wrapped.wheres.add(subqueryKeyIsNull(fk))
    return wrapped
  }

  private fun addSelects(match: Query, mySQLQuery: MySQLQuery, with: MySQLWith, isReferencedElsewhere: Boolean) {
    if (match.`return` != null) addReturnFunctionalJoins(match, with, mySQLQuery.nodeToTableMap)
    val isAggregate = match.`return`?.any { it.function?.iri == COUNT_FUNCTION_IRI } == true
    // an aggregate collapses rows to one per entity, so only grouped columns can be selected, not table.*
    if (isReferencedElsewhere && !isAggregate) {
      with.selects.add(MySQLSelect("${with.table.alias ?: with.table.table}.*"))
      for ((propIri, field) in with.table.fields) {
        if (field.join == null) continue
        val joinAlias = functionalJoinAlias(propIri, field)
        if (with.joins.any { it.tableToAlias == joinAlias }) {
          with.selects.add(MySQLSelect(qualifyField(joinAlias, field.field), propIri.substringAfterLast('#')))
        }
      }
    } else {
      with.selects.add(getDefaultSelect(with.table))
    }
    with.entityKeyField = getEntityKeyFieldName(with.table)
    if (match.`return` != null) {
      val selects =
        selectCompiler.getSelects(
          with.table,
          match.`return`,
          with.alias,
          mySQLQuery.nodeToTableMap,
        )
      with.selects.addAll(selects.filterNot { it.alias != null && it in with.selects })
    }
    for (propIri in carryPropertiesStack.lastOrNull().orEmpty()) {
      val alias = propIri.substringAfterLast('#')
      if (with.selects.none { it.alias == alias }) {
        val field = getPropertyNameByTableAndPropertyIri(with.table, propIri).field
        with.selects.add(MySQLSelect(qualifyField(with.table.alias ?: with.table.table, field), alias))
      }
    }
    if (isAggregate) {
      with.groupByColumns.addAll(with.selects.filterNot { it.isAggregate }.map { it.name }.distinct())
    }
  }

  /** Joins the tables holding functional properties this match's own table is ordered by. */
  private fun addOrderByFunctionalJoins(match: Query, with: MySQLWith) {
    for (prop in match.orderBy.property) {
      if (prop.nodeRef != null) continue
      val field = getPropertyNameByTableAndPropertyIri(with.table, prop.iri)
      if (field.join == null) continue
      val fromRef = with.fromAlias ?: with.table.alias ?: with.table.table
      whereCompiler.addFunctionalPropertyJoin(with, with.table, fromRef, prop.iri, field)
    }
  }

  /** Joins the tables holding functional properties returned directly from this match's own table. */
  private fun addReturnFunctionalJoins(match: Query, with: MySQLWith, nodeToTableMap: Map<String, Table>) {
    for (ret in match.`return`) {
      if (ret.iri == null || !selectCompiler.isOwnTableReturn(ret, nodeToTableMap, with.table)) continue
      val field = getPropertyNameByTableAndPropertyIri(with.table, ret.iri)
      if (field.join == null) continue
      val fromRef = with.fromAlias ?: with.table.alias ?: with.table.table
      whereCompiler.addFunctionalPropertyJoin(with, with.table, fromRef, ret.iri, field)
    }
  }

  private fun getDefaultSelect(table: Table): MySQLSelect {
    val field = getEntityKeyFieldName(table)
    if (table.dataModel == queryTypeOfTable.dataModel)
      return MySQLSelect("${table.table}.$field")
    return MySQLSelect("${table.alias ?: table.table}.$field")
  }

  private fun getEntityKeyFieldName(table: Table): String {
    val (fk, _) = resolveForeignKeyByDataModel(table, queryTypeOfTable)
    return fk ?: throw SQLConversionException(
      "No relationship between ${table.table} and ${queryTypeOfTable.table}"
    )
  }

  /** The logic optimiser assigns every match its `as`; it is used verbatim as the CTE alias. */
  private fun requireAs(match: Query): String {
    return match.`as` ?: throw SQLConversionException(
      "Match has no 'as' assigned by the logic optimiser: ${match.name ?: match.typeOf?.iri ?: match.`is`?.iri ?: match.from ?: "unnamed"}"
    )
  }
}
