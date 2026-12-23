package org.endeavourhealth.imapi.transforms.imqtosql

import org.endeavourhealth.imapi.model.sql.MySQLQuery
import org.endeavourhealth.imapi.model.sql.MySQLSelect
import org.endeavourhealth.imapi.model.sql.MySQLWith

/**
 * Narrows each step's `source.*` select to the columns that later steps and the final select read from it.
 *
 * A step selecting every column of e.g. observation makes MySQL copy whole rows, including its TEXT column, into every
 * temporary table it builds for the step (CTE materialisation, DISTINCT, window sorts), and a TEXT column forces those
 * tables onto disk. Measured on demo_compass, "latest diabetes code, not resolved since" ran in 8.5 ms instead of 13.9.
 *
 * The steps are visited last to first, so every later step is already narrowed and its SQL names exactly the columns it
 * reads; a step's needs are then the `step.column` references found in that SQL. A step is left as it is if any later
 * SQL still reads all of it (`step.*`). Every step keeps its entity key, a step reading a base table also keeps that
 * table's primary key, and DISTINCT is decided before narrowing, so each step keeps the rows it had: counts and
 * "first N" rankings over it do not change.
 *
 * Run it last, once the query is complete: it reads the final select and the injected filters as well.
 */
internal object ColumnPruning {
  private const val ALL = "*"
  private val STAR_SELECT = Regex("^(`?)(\\w+)\\1\\.\\*$")

  fun prune(query: MySQLQuery) {
    val finalSql = buildString {
      query.selects.forEach { appendLine(it.toSql()) }
      query.withs.lastOrNull()?.let { appendLine("FROM ${it.alias}") }
      query.joins.forEach { appendLine(it.toSql()) }
      query.savingAs?.let { appendLine(it) }
    }
    val withs = query.withs
    val stepNames = withs.map { it.alias.trim('`') }.toSet()
    for (i in withs.indices.reversed()) {
      val with = withs[i]
      val name = with.alias.trim('`')
      val laterSql = sequenceOf(finalSql) + (i + 1 until withs.size).asSequence().map { withs[it].toSql() }
      val refs = laterSql.flatMap { columnRefs(name, it) }.toMutableSet()
      // the final select reads its FROM step's columns by bare name too (a dataset's JSON_OBJECT values)
      if (i == withs.lastIndex) refs += bareColumnNames(finalSql) - stepNames
      pruneWith(with, if (ALL in refs) null else refs, stepNames)
    }
  }

  /** Narrows [with] to [needed] (null: keep every column), then its sub-select to what [with] reads from it. */
  private fun pruneWith(with: MySQLWith, needed: Set<String>?, stepNames: Set<String>) {
    with.freezeDistinct()
    if (with.unionWiths.isNotEmpty()) {
      // union branches line up by position, so only their insides are narrowed
      with.unionWiths.forEach { pruneWith(it, null, stepNames) }
      return
    }
    if (needed != null) narrowStarSelect(with, needed, stepNames)
    val subQuery = with.subQuery ?: return
    val refs = columnRefs(with.subQueryAlias, with.ownClausesSql())
    pruneWith(subQuery, if (ALL in refs) null else refs, stepNames)
  }

  private fun narrowStarSelect(with: MySQLWith, needed: Set<String>, stepNames: Set<String>) {
    val stars = with.selects.withIndex().filter { it.value.alias == null && STAR_SELECT.matches(it.value.name) }
    val (index, star) = stars.singleOrNull() ?: return
    val source = star.name.removeSuffix(".*")

    // A base table's primary key keeps its rows distinct, so a DISTINCT step drops no more rows than before. A step
    // reading another step needs nothing extra: that step's rows already carry whatever keeps them apart.
    val readsNamedTable = with.subQuery == null && with.fromAlias == null && source.trim('`') == (with.table.alias ?: with.table.table)
    // A `from` step's table is a copy of the base table's mapping renamed to the earlier step, so it still has a primary
    // key, but the step may not provide that column (a union of branches has only the key and carried properties).
    val readsStep = readsNamedTable && with.table.table.trim('`') in stepNames
    // with no key known to keep its rows apart, a DISTINCT step must keep every column or it could drop more rows
    if (readsStep && with.distinct == true) return
    val readsBaseTable = readsNamedTable && !readsStep
    val rowKey = with.table.primaryKey.takeIf { readsBaseTable && it.isNotEmpty() }

    // named selects (row numbers, functional joins, returned properties) are kept as they are
    val provided = with.selects.mapNotNull { it.alias }.toSet()
    val columns = (listOfNotNull(with.entityKeyField, rowKey) + needed.sorted())
      .distinct()
      .filter { it !in provided }
    if (columns.isEmpty()) return

    with.selects.removeAt(index)
    with.selects.addAll(index, columns.map { MySQLSelect("$source.${quoteIfNeeded(it)}") })
  }

  private fun quoteIfNeeded(column: String) = if (PLAIN_NAME.matches(column)) column else "`$column`"
  private val PLAIN_NAME = Regex("\\w+")

  /**
   * The columns [sql] reads from the table or step named [name] (as `name.col`, `` `name`.col `` or
   * `` `name`.`a col` ``), with [ALL] for `name.*`. A name inside a longer name or after a schema (`x.name.col`) does
   * not count.
   */
  internal fun columnRefs(name: String, sql: String): Set<String> =
    Regex("(?<![\\w`.])`?${Regex.escape(name)}`?\\.(?:`([^`]+)`|(\\w+)|(\\*))")
      .findAll(sql)
      .map { m -> m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { ALL } }
      .toSet()

  /**
   * Quoted names that stand alone in [sql], neither qualified (`` x.`a` ``), qualifying (`` `a`.x ``) nor naming an
   * output column (`` AS `a` ``): the columns it reads without saying from where. Step names in FROM and JOIN also
   * match; the caller removes them.
   */
  internal fun bareColumnNames(sql: String): Set<String> =
    Regex("(?<![.\\w`])(?<!AS )`([^`]+)`(?!\\s*\\.)")
      .findAll(sql)
      .map { it.groupValues[1] }
      .toSet()
}
