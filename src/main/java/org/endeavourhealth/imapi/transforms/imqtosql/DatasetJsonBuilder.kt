package org.endeavourhealth.imapi.transforms.imqtosql

import org.endeavourhealth.imapi.errorhandling.SQLConversionException
import org.endeavourhealth.imapi.model.sql.MySQLQuery
import org.endeavourhealth.imapi.model.sql.MySQLSelect
import org.endeavourhealth.imapi.model.sql.MySQLWith
import org.endeavourhealth.imapi.model.sql.quoteIdentifier

internal object DatasetJsonBuilder {
  fun build(newMySqlQuery: MySQLQuery): String {
    val selects = columnSelects(newMySqlQuery.withs, newMySqlQuery.withs.lastIndex)
      ?: throw SQLConversionException("No selects found in last with")

    return buildString {
      append("JSON_OBJECT(\n")
      append(
        selects
          .filterNot { it.alias == "id" }
          .joinToString(",\n") { select ->
            val rawAliasOrName = (select.alias ?: select.name).replace("`", "")
            val key = "\"${rawAliasOrName.replace("\\", "\\\\").replace("\"", "\\\"")}\""
            val value = if (select.alias != null) {
              quoteIdentifier(rawAliasOrName)
            } else {
              select.name
            }
            " $key, $value"
          }
      )
      append("\n)")
    }
  }

  private fun isStarOnly(with: MySQLWith) = with.selects.size == 1 && with.selects.first().name.contains("*")

  /** The named columns the CTE at [index] outputs, looking through CTEs that only re-select an earlier one's rows. */
  private fun columnSelects(withs: List<MySQLWith>, index: Int): List<MySQLSelect>? {
    val with = withs.getOrNull(index) ?: return null
    if (!isStarOnly(with)) {
      return with.selects.filterNot { isEntityKeySelect(it, with.entityKeyField) || (it.name.contains("*") && !it.isAggregate) }
    }
    with.subQuery?.let { sub -> return sub.selects.filterNot { it.alias == null || it.alias == ROW_NUMBER_ALIAS } }
    val previous = withs.getOrNull(index - 1) ?: return null
    // e.g. a `then` step (SELECT DISTINCT Latest_x.*) carries the columns of the step it filters
    if (isStarOnly(previous)) return columnSelects(withs, index - 1)
    return previous.selects.filterNot { it.alias == ROW_NUMBER_ALIAS || isEntityKeySelect(it, null) }
  }

  // the bare key select identifies the row; an aliased one is a requested column
  private fun isEntityKeySelect(select: MySQLSelect, entityKeyField: String?) =
    select.alias == null && (select.name == "patient.id" || (entityKeyField != null && select.name.endsWith(".$entityKeyField")))
}
