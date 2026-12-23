package org.endeavourhealth.imapi.transforms.imqtosql

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.requests.QueryRequest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A match with `from` (e.g. the `then` of "latest HYP/HYPRES code, then it is HYP") must filter the rows of the
 * named step, not re-read the base table for the same patients.
 */
class FromStepTest {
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
  fun fromStepFiltersTheNamedStepRows() {
    val then = cte(sqlFor("thenFromLatest.json"), "then_HYP_COD_date_lte_search_date")

    assertTrue(then.contains("FROM Latest_HYPRES_COD_HYP_COD_lte"), then)
    // the concept set is a semi-join (IN), not a join that could repeat rows
    assertTrue(then.contains("Latest_HYPRES_COD_HYP_COD_lte.core_concept_id IN ("), then)
    assertTrue(then.contains("value_set.parent = 'http://snomed.info/sct#999006611000230105'"), then)
    assertFalse(then.contains("JOIN dataset.concept_tct"), then)
    assertFalse(then.contains("FROM observation"), then)
    assertFalse(then.contains("observation.patient_id"), then)
    // a filter over one step's whole rows, with no join, cannot repeat a row, so it needs no DISTINCT
    assertFalse(then.contains("SELECT DISTINCT"), then)
  }
}
