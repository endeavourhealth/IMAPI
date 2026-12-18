package org.endeavourhealth.imapi.transforms.imqtosql

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.requests.QueryRequest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * `is` entries with `exclude: true` (e.g. HF1's "episodicity is not Ongoing / End of problem") must exclude those
 * concepts, and must keep rows with no concept recorded rather than dropping them through an inner join.
 */
class ExcludedConceptTest {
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
  fun excludedConceptsBecomeNotExists() {
    val latest = cte(sqlFor("excludedEpisodicity.json"), "Latest_HF_COD_HFRES_COD")

    // the included concepts are a semi-join (IN) on the concept column
    assertTrue(latest.contains("observation.core_concept_id IN ("), latest)
    assertTrue(latest.contains("value_set.parent = 'http://snomed.info/sct#999013691000230108'"), latest)
    // the excluded ones are a NOT EXISTS lookup on the episodicity column, with no join that would drop NULLs
    assertTrue(latest.contains("NOT EXISTS ("), latest)
    assertTrue(latest.contains("excluded_concept.im1dbid = observation.episodicity_concept_id"), latest)
    assertTrue(latest.contains("excluded_concept.parent = 'http://snomed.info/sct#303350001'"), latest)
    assertTrue(latest.contains("excluded_concept.parent = 'http://endhealth.info/im#1001891000252104'"), latest)
    assertFalse(latest.contains("ON observation.episodicity_concept_id"), latest)
    assertFalse(latest.contains("concept_tct_episodicity_concept_id"), latest)
  }
}
