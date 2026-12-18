package org.endeavourhealth.imapi.transforms.imqtosql

import org.endeavourhealth.imapi.model.sql.MySQLPropertyValueWhere
import org.endeavourhealth.imapi.model.sql.MySQLQuery
import org.endeavourhealth.imapi.model.sql.MySQLSelect
import org.endeavourhealth.imapi.model.sql.MySQLWith
import org.endeavourhealth.imapi.model.sql.Table
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A step the query repeats under another alias (e.g. "earliest BMI" at the start of each BMI band) is computed once:
 * each later copy only re-selects the original's rows.
 */
class RepeatedStepsTest {
  private val observation = Table(table = "observation")

  /** "Observations over [value]", read from the step [from] (or the observation table). */
  private fun step(alias: String, value: Int, from: String? = null) = MySQLWith(
    table = if (from == null) observation else observation.copy(table = from),
    alias = alias,
    selects = mutableListOf(MySQLSelect("${from ?: "observation"}.*")),
    wheres = mutableListOf(MySQLPropertyValueWhere("result_value", ">", value.toString(), table = from ?: "observation")),
    entityKeyField = "patient_id",
  )

  private fun queryOf(vararg withs: MySQLWith) = MySQLQuery(withs = withs.toMutableList())

  @Test
  fun aCopyReadsTheOriginal() {
    val query = queryOf(step("`Earliest`", 15), step("`Over_50`", 50, "Earliest"), step("`Earliest_2`", 15))

    RepeatedSteps.reuse(query)

    val copy = query.withs[2].bodySql()
    assertTrue(copy.contains("SELECT `Earliest`.*"), copy)
    assertTrue(copy.contains("FROM `Earliest`"), copy)
    assertFalse(copy.contains("result_value"), copy)
    assertEquals("`Earliest_2`", query.withs[2].alias)
  }

  @Test
  fun aStepOnACopyIsACopyOfTheStepOnTheOriginal() {
    val query = queryOf(
      step("`Earliest`", 15), step("`Over_50`", 50, "Earliest"),
      step("`Earliest_2`", 15), step("`Over_50_2`", 50, "Earliest_2"),
    )

    RepeatedSteps.reuse(query)

    val copy = query.withs[3].bodySql()
    assertTrue(copy.contains("FROM `Over_50`"), copy)
    assertFalse(copy.contains("result_value"), copy)
  }

  @Test
  fun differentStepsAreKept() {
    val query = queryOf(step("`Over_50`", 50), step("`Over_51`", 51))

    RepeatedSteps.reuse(query)

    assertTrue(query.withs[1].bodySql().contains("result_value > 51"), query.withs[1].bodySql())
  }
}
