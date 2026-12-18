package org.endeavourhealth.imapi.transforms.imqtosql

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.requests.QueryRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Steps select only the columns later steps read, not every column of their table: a wide row (with observation's TEXT
 * column) makes MySQL write every temporary table of the step to disk.
 */
class ColumnPruningTest {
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
  fun noStepSelectsAWholeObservationRow() {
    val sql = sqlFor("notExistsLatest.json")
    assertFalse(sql.contains("observation.*"), sql)
  }

  @Test
  fun latestStepKeepsWhatTheAntiJoinReads() {
    val latest = cte(sqlFor("notExistsLatest.json"), "Latest_DM_COD_lte")

    // the anti-join compares dates against the latest code, and joins and returns on the patient
    assertTrue(latest.contains("observation.patient_id"), latest)
    assertTrue(latest.contains("observation.clinical_effective_date"), latest)
    // the primary key keeps the window's rows exactly as they were
    assertTrue(latest.contains("observation.id"), latest)
  }

  @Test
  fun antiJoinMatchesReadOnlyTheKey() {
    val antiJoin = cte(sqlFor("notExistsLatest.json"), "not_Latest_DMRES_COD")

    // the inner rows are only tested for a match on the patient
    assertTrue(antiJoin.contains("SELECT observation.patient_id, observation.id\n"), antiJoin)
  }

  @Test
  fun fromStepKeepsWhatItFilters() {
    val sql = sqlFor("thenFromLatest.json")

    // the step filtered by a later `from` keeps the concept it is filtered on
    assertFalse(sql.contains("observation.*"), sql)
    assertTrue(cte(sql, "Latest_HYPRES_COD_HYP_COD_lte").contains("core_concept_id"), sql)
  }

  @Test
  fun columnReferencesMatchWholeNamesOnly() {
    val sql = "x.a, `x`.b, `x`.`c`, `x`.`d e`, not_x.f, s.x.g, x.*"
    assertEquals(setOf("a", "b", "c", "d e", "*"), ColumnPruning.columnRefs("x", sql))
  }

  @Test
  fun bareNamesAreThoseNotQualifiedOrDefined() {
    val sql = "JSON_OBJECT(\"Date\", `Date`, \"Concept ID\", `Concept ID`) AS `json`, `step`.id, t.`q` FROM `step`"
    assertEquals(setOf("Date", "Concept ID", "step"), ColumnPruning.bareColumnNames(sql))
  }
}
