package org.endeavourhealth.imapi.transforms.imqtosql

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.requests.QueryRequest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A `notExists` match with `orderBy` (e.g. "no resolved code after the latest diabetes code") must keep only the
 * patients with no matching row at all. A patient with two resolved codes must not slip through via `rn = 2`.
 */
class NotExistsOrderByTest {
  private fun sqlFor(resource: String): String {
    val json = javaClass.getResource("/IMQToMySQLTestQueries/$resource")!!.readText()
    val query = ObjectMapper()
      .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
      .readValue(json, Query::class.java)
    return IMQtoSQLConverterKotlin(QueryRequest().setQuery(query)).sql!!
  }

  /** The body of the CTE whose alias starts with [aliasPrefix], up to its row-count comment. */
  private fun cte(sql: String, aliasPrefix: String): String {
    val start = sql.indexOf("`$aliasPrefix")
    assertTrue(start >= 0, "CTE $aliasPrefix not found in:\n$sql")
    return sql.substring(start, sql.indexOf("-- row count", start))
  }

  @Test
  fun notExistsKeepsOnlyRowsWithNoMatch() {
    val antiJoin = cte(sqlFor("notExistsLatest.json"), "not_Latest_DMRES_COD")

    assertTrue(antiJoin.contains("RIGHT JOIN `Latest_DM_COD_lte`"), antiJoin)
    assertTrue(antiJoin.contains("`sq`.patient_id IS NULL"), antiJoin)
    assertFalse(antiJoin.contains("rn != "), antiJoin)
    assertFalse(antiJoin.contains("rn` != "), antiJoin)
    // the anti-join never filters on a row number, so none is computed, and neither layer deduplicates
    assertFalse(antiJoin.contains("ROW_NUMBER()"), antiJoin)
    assertFalse(antiJoin.contains("SELECT DISTINCT"), antiJoin)
    // without DISTINCT, the sub-select must still be materialised, or MySQL runs the RIGHT JOIN row by row
    assertTrue(antiJoin.contains("SELECT /*+ NO_MERGE(sq) */ "), antiJoin)
  }

  @Test
  fun latestStepNeedsNoDistinct() {
    val latest = cte(sqlFor("notExistsLatest.json"), "Latest_DM_COD_lte")

    // the row number makes every row unique, so neither the window layer nor the rn filter deduplicates
    assertTrue(latest.contains("ROW_NUMBER() OVER(PARTITION BY"), latest)
    assertFalse(latest.contains("SELECT DISTINCT"), latest)
  }

  @Test
  fun cohortInsertHasOneRowPerEntity() {
    val sql = sqlFor("notExistsLatest.json")

    assertTrue(sql.startsWith("INSERT INTO dataset.cohort_results"), sql)
    assertTrue(sql.contains("\nSELECT /*+ SET_VAR(internal_tmp_mem_storage_engine=MEMORY) */ DISTINCT "), sql)
  }
}
