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
  }
}
