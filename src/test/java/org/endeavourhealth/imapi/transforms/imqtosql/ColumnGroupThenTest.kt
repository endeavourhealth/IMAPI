package org.endeavourhealth.imapi.transforms.imqtosql

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.requests.QueryRequest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A report column group's own `then` (e.g. "latest BMI, then dated in the last 15 months") is not flattened by the
 * logical view, so the converter must add it as a step filtering the latest rows, and read the result from that step.
 */
class ColumnGroupThenTest {
  private val latest = "Latest_Body_mass_index_observable_entity_etc"
  private val then = "then_date_is_between_15_Months_inc_and_1_etc"

  private fun sqlFor(resource: String): String {
    val json = javaClass.getResource("/IMQToMySQLTestQueries/$resource")!!.readText()
    val query = ObjectMapper()
      .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
      .readValue(json, Query::class.java)
    return IMQtoSQLConverterKotlin(QueryRequest().setQuery(query)).sql!!
  }

  /** The body of the CTE named [alias], up to its row-count comment. */
  private fun cte(sql: String, alias: String): String {
    val start = sql.indexOf("`$alias` AS (")
    assertTrue(start >= 0, "CTE $alias not found in:\n$sql")
    return sql.substring(start, sql.indexOf("-- row count", start))
  }

  @Test
  fun columnGroupThenFiltersTheLatestRows() {
    val sql = sqlFor("columnGroupThen.json")
    val thenStep = cte(sql, then)

    assertTrue(thenStep.contains("FROM $latest"), thenStep)
    assertTrue(thenStep.contains(">= DATE_SUB(\$searchDate, INTERVAL 15 MONTH)"), thenStep)
    assertTrue(thenStep.contains("<= DATE_SUB(\$searchDate, INTERVAL 1 DAY)"), thenStep)

    // the rows are read from the then step, with the column group's returned columns carried through it
    val finalSelect = sql.substring(sql.lastIndexOf("SELECT /*+"))
    assertTrue(finalSelect.contains("FROM `$then`"), finalSelect)
    assertTrue(finalSelect.contains("\"patient\", `patient`"), finalSelect)
    assertTrue(finalSelect.contains("\"Y-N\", `Y-N`"), finalSelect)
  }
}
