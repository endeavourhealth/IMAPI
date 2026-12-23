package org.endeavourhealth.imapi.model.sql

import org.endeavourhealth.imapi.model.imq.Bool

data class MySQLWith(
  var table: Table = Table(),
  var alias: String = "",
  var wheres: MutableList<MySQLWhere> = mutableListOf(),
  val selects: MutableList<MySQLSelect> = mutableListOf(),
  var joins: MutableList<MySQLJoin> = mutableListOf(),
  val whereBool: Bool = Bool.and,
  val exclude: Boolean = false,
  var orderBy: MySQLOrderBy? = null,
  val fromAlias: String? = null,
  val unionWiths: MutableList<MySQLWith> = mutableListOf(),
  val unionAll: Boolean = false,
  var subQuery: MySQLWith? = null,
  var isStep: Boolean = false,
  val groupByColumns: MutableList<String> = mutableListOf(),
  var havingClause: String? = null,
  var entityKeyField: String? = null,
  val isCohortRef: Boolean = false,
  var isCarrierAliased: Boolean = false,
  /**
   * Whether the step is rendered `SELECT DISTINCT`. True or false forces it; null (the default) decides from the
   * step's shape, see [needsDistinct]. DISTINCT costs a deduplicating temporary table over every selected column, so
   * it is left off where the rows cannot repeat.
   */
  var distinct: Boolean? = null,
  /**
   * Keep [subQuery] a materialised derived table (`NO_MERGE`) instead of letting MySQL merge it into this select. An
   * anti-join needs this: merged, its RIGHT JOIN becomes a per-row lookup of every matching row (measured 10x slower);
   * materialised, the matching rows are found once. DISTINCT used to force materialisation as a side effect.
   */
  var materializeSubquery: Boolean = false,
) {
  /** The name [subQuery] is given in this step's FROM clause. */
  val subQueryAlias: String get() = fromAlias ?: "sq"

  /**
   * Fixes the automatic DISTINCT decision ([distinct] null) as it stands now. Call it before narrowing a step's
   * `source.*` select, so the step keeps the DISTINCT its original projection needed.
   */
  fun freezeDistinct() {
    if (distinct == null) distinct = needsDistinct()
  }

  /** The step's query, without its `alias AS (...)` wrapper. */
  fun bodySql(): String = if (unionWiths.isNotEmpty()) toUnionSqlBody() else toSqlBody()

  /** This step's own clauses (selects, joins, filters, grouping, ordering), without its sub-select or union branches. */
  fun ownClausesSql(): String = buildString {
    selects.forEach { appendLine(it.toSql()) }
    joins.forEach { appendLine(it.toSql()) }
    wheres.forEach { appendLine(it.toSql()) }
    groupByColumns.forEach { appendLine(it) }
    havingClause?.let { appendLine(it) }
    orderBy?.let { appendLine(it.toSql()) }
  }
  /**
   * Every step's rows are already free of duplicates (each one is deduplicated, or cannot repeat by this rule), so a
   * step that reads a single source with no joins and keeps its whole rows (`source.*`) cannot repeat a row either.
   * Joins can fan rows out, and a narrower projection (a key, a grouping) can collapse distinct rows into equal ones.
   */
  private fun needsDistinct(): Boolean {
    if (subQuery != null || unionWiths.isNotEmpty() || joins.isNotEmpty() || groupByColumns.isNotEmpty()) return true
    val source = fromAlias ?: table.alias ?: table.table
    return selects.none { it.alias == null && it.name == "$source.*" }
  }

  private fun selectKeyword(): String = buildString {
    append("SELECT")
    // an optimizer hint must come straight after SELECT, before DISTINCT
    if (materializeSubquery && subQuery != null) append(" /*+ NO_MERGE($subQueryAlias) */")
    if (distinct ?: needsDistinct()) append(" DISTINCT")
  }

  private fun toSqlBody(): String {
    if (unionWiths.isNotEmpty()) return toUnionSqlBody()

    val selectSql = selects.joinToString(", ") { sel ->
      sel.toSql()
    }

    val whereSql = wheres
      ?.takeIf { it.isNotEmpty() }
      ?.joinToString(" ${whereBool.name} ") { it.toSql() }

    val joinSql = joins
      ?.takeIf { it.isNotEmpty() }
      ?.joinToString("\n") { it.toSql() }

    val orderBySql = orderBy?.toSql()

    return buildString {
      appendLine("${selectKeyword()} $selectSql")
      if (subQuery != null) {
        appendLine("FROM (")
        appendLine(subQuery!!.toSqlBody().prependIndent("  "))
        appendLine(") $subQueryAlias")
      } else {
        val fromBase = fromAlias ?: table.table
        val aliasSql = if (fromAlias == null) (table.alias?.let { " $it" } ?: "") else ""
        appendLine("FROM $fromBase$aliasSql")
      }

      if (joinSql != null) {
        appendLine(joinSql)
      }

      if (whereSql != null) {
        appendLine("  WHERE $whereSql")
      }

      if (groupByColumns.isNotEmpty()) {
        appendLine("  GROUP BY ${groupByColumns.joinToString(", ")}")
      }

      if (havingClause != null) {
        appendLine("  HAVING $havingClause")
      }

      if (orderBySql != null) {
        append(orderBySql)
      }
    }
  }

  private fun toUnionSqlBody(): String {
    val unionKeyword = if (unionAll) "UNION ALL" else "UNION"
    val unionSql = unionWiths.joinToString("\n$unionKeyword\n") { unionWith ->
      "(${unionWith.toSqlBody()})"
    }
    val orderBySql = orderBy?.toSql()
    return if (orderBySql != null) {
      "$unionSql\n$orderBySql"
    } else {
      unionSql
    }
  }

  fun toSql(): String {
    val body = if (unionWiths.isNotEmpty()) toUnionSqlBody() else toSqlBody()
    return buildString {
      appendLine("$alias AS (")
      appendLine(body.prependIndent("  "))
      appendLine(")")
      appendLine("-- row count: SELECT COUNT(*) FROM $alias")
    }
  }
}

