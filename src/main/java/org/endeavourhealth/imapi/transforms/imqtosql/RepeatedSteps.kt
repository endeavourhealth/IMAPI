package org.endeavourhealth.imapi.transforms.imqtosql

import org.endeavourhealth.imapi.model.sql.MySQLQuery
import org.endeavourhealth.imapi.model.sql.MySQLSelect
import org.endeavourhealth.imapi.model.sql.MySQLWith

/**
 * Computes a step that the query repeats only once.
 *
 * A definition can name the same match several times (e.g. each of 58 BMI bands starts from "earliest BMI in the
 * year"), and each is compiled to its own step under its own alias, so MySQL scans and ranks the same rows again for
 * each. Here every later copy becomes `copy AS (SELECT original.* FROM original)`: the steps that use the copy keep
 * their alias, nothing else changes, and MySQL computes the original once and merges the pass-through away.
 *
 * Two steps are copies when their SQL is the same once copies they read from are named by their original, so a copy
 * of a step built on a copy is found too. Run it before [ColumnPruning], which then narrows the pass-throughs and their
 * originals together.
 */
internal object RepeatedSteps {
  fun reuse(query: MySQLQuery) {
    val originalByBody = HashMap<String, MySQLWith>()
    val originalNameOf = HashMap<String, String>()
    for ((index, with) in query.withs.withIndex()) {
      val body = normalise(with.bodySql(), originalNameOf)
      val original = originalByBody[body]
      if (original == null) {
        originalByBody[body] = with
        continue
      }
      originalNameOf[with.alias.trim('`')] = original.alias.trim('`')
      query.withs[index] = passThrough(with, original)
    }
  }

  private fun passThrough(copy: MySQLWith, original: MySQLWith) = MySQLWith(
    table = original.table,
    alias = copy.alias,
    selects = mutableListOf(MySQLSelect("${original.alias}.*")),
    fromAlias = original.alias,
    entityKeyField = original.entityKeyField,
    exclude = copy.exclude,
    isCohortRef = original.isCohortRef,
    isCarrierAliased = original.isCarrierAliased,
    distinct = false, // the original's own rows
  )

  /**
   * [sql] with each copy it reads named by its original, without identifier quotes (the same name is quoted in some
   * places and not others), and with runs of whitespace made single spaces.
   */
  private fun normalise(sql: String, originalNameOf: Map<String, String>): String {
    var text = sql.replace("`", "")
    for ((copy, original) in originalNameOf) {
      text = Regex("(?<!\\w)${Regex.escape(copy)}(?!\\w)").replace(text, Regex.escapeReplacement(original))
    }
    return text.replace(Regex("\\s+"), " ").trim()
  }
}
