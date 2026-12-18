package org.endeavourhealth.imapi.model.sql

import org.endeavourhealth.imapi.model.imq.Node
import org.endeavourhealth.imapi.errorhandling.SQLConversionException
import org.endeavourhealth.imapi.model.imq.Entail

interface MySQLWhere {
  val property: String?
  val sqlTemplate: String
  val args: Map<String, String>?
  var and: MutableList<MySQLWhere>?
  var or: MutableList<MySQLWhere>?
  val not: Boolean?
  val table: String?
  fun baseSql(): String {
    if (args == null) return sqlTemplate
    var resolved = sqlTemplate
    for ((key, value) in args) {
      resolved = resolved.replace("{$key}", value)
    }
    return resolved
  }

  fun toSql(): String {
    val parts = mutableListOf<String>()
    val base = baseSql()
    if (base.isNotBlank()) {
      parts.add(base)
    }

    and?.takeIf { it.isNotEmpty() }?.let {
      parts.add(
        it.joinToString(
          separator = " AND ",
          prefix = "(",
          postfix = ")"
        ) { child -> child.toSql() }
      )
    }

    or?.takeIf { it.isNotEmpty() }?.let {
      parts.add(
        it.joinToString(
          separator = " OR ",
          prefix = "(",
          postfix = ")"
        ) { child -> child.toSql() }
      )
    }

    return when (parts.size) {
      0 -> ""
      1 -> parts.first()
      else -> parts.joinToString(
        separator = " AND ",
        prefix = "(",
        postfix = ")"
      )
    }
  }
}

class MySQLBoolWhere(
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val property: String? = null,
  override val args: Map<String, String>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val sqlTemplate = ""
}

class MySQLCompareWhere(
  override val property: String,
  val operator: String,
  val right: String,
  val value: String,
  val units: String? = null,
  val qualifier: String? = null,
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val sqlTemplate: String
    get() {
      val prop = qualifyField(table?.let { "`$it`" }, property)
      val base =
        if (units != null) {
          when (units) {
            "DAY", "MONTH", "YEAR" -> {
              val isNegative = value.trim().startsWith("-")
              val magnitude = if (isNegative) value.trim().removePrefix("-") else value
              val function = if (isNegative) "DATE_SUB" else "DATE_ADD"
              "($prop) $operator $function($right, INTERVAL $magnitude $units)"
            }

            else -> throw SQLConversionException("Unsupported unit $units")
          }
        } else if (qualifier != null) {
          when (qualifier) {
            "QUARTER" -> "((CAST(YEAR($prop) AS SIGNED) - CAST(YEAR($right) AS SIGNED)) * 4 + (CAST(QUARTER($prop) AS SIGNED) - CAST(QUARTER($right) AS SIGNED))) $operator $value"
            "FISCAL_YEAR" -> "(YEAR(DATE_SUB($prop, INTERVAL 3 MONTH)) + 1) - (YEAR(DATE_SUB($right, INTERVAL 3 MONTH)) + 1) $operator $value"
            "DAY" -> "DATEDIFF($prop, $right) $operator $value"
            "MONTH" -> "PERIOD_DIFF(DATE_FORMAT($prop, '%Y%m'), DATE_FORMAT($right, '%Y%m')) $operator $value"
            "YEAR" -> "(CAST(YEAR($prop) AS SIGNED) - CAST(YEAR($right) AS SIGNED)) $operator $value"
            else -> "$prop - $right $operator $value"
          }
        } else "($prop) $operator $right"
      return if (not == true) "NOT ($base)" else base
    }
}

class MySQLPropertyValueWhere(
  override val property: String,
  val operator: String,
  val value: String,
  val qualifier: String? = null,
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val sqlTemplate: String
    get() {
      val prop = qualifyField(table?.let { "`$it`" }, property)
      val base = if (qualifier != null) {
        when (qualifier) {
          "QUARTER" -> "(YEAR($prop) $operator YEAR($value) AND (QUARTER($prop) $operator QUARTER($value)))"
          "FISCAL_YEAR" -> "(YEAR(DATE_SUB($prop, INTERVAL 3 MONTH)) + 1) $operator (YEAR(DATE_SUB($value, INTERVAL 3 MONTH)) + 1)"
          else -> "$qualifier($prop) $operator $qualifier($value)"
        }
      } else {
        "$prop $operator $value"
      }
      return if (not == true) "NOT ($base)" else base
    }
}

class MySQLNotExistsWhere(
  val outerTable: String,
  val outerKey: String,
  val innerTable: String,
  val innerKey: String,
  val innerWheres: List<MySQLWhere> = emptyList(),
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val property: String? = null
  override val sqlTemplate: String
    get() {
      val outer = outerTable.trim('`')
      val inner = innerTable.trim('`')
      // a schema-qualified table is referenced as-is; a CTE alias is quoted
      val innerRef = if (inner.contains('.')) inner else "`$inner`"
      val conditions = listOf("`$outer`.$outerKey = $innerRef.$innerKey") + innerWheres.map { it.toSql() }
      val body = "(\n    SELECT 1 FROM $innerRef\n    WHERE ${conditions.joinToString(" AND ")}\n  )"
      return if (not == true) "EXISTS $body" else "NOT EXISTS $body"
    }
}

class MySQLPropertyIsNullWhere(
  override val property: String,
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val sqlTemplate: String
    get() {
      val prop = qualifyField(table?.let { "`$it`" }, property)
      val base = "$prop IS NULL"
      return if (not == true) "$prop IS NOT NULL" else base
    }
}


class MySQLPropertyRangeWhere(
  override val property: String,
  val operator: String,
  val value: String,
  val value2: String,
  val operator2: String,
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val sqlTemplate: String
    get() {
      val prop = qualifyField(table?.let { "`$it`" }, property)
      val base = "$prop $operator $value AND $prop $operator2 $value2"
      return if (not == true) "NOT ($base)" else base
    }
}

class MySQLPropertyIsWhere(
  override val property: String,
  val values: List<Node>,
  val operator: String = "=",
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
  val conceptTable: String = "concept_tct",
) : MySQLWhere {

  override val sqlTemplate: String
    get() = ""

  override fun baseSql(): String {
    val blocks = values.map { node ->
      val base = conceptMatchSql(conceptTable, node, operator)
      if (not == true) "NOT ($base)" else base
    }
    val sql = blocks.joinToString(" OR ", prefix = "(", postfix = ")")
    if (args == null) return sql
    var resolved = sql
    for ((key, value) in args) {
      resolved = resolved.replace("{$key}", value)
    }
    return resolved
  }
}

/**
 * The condition that a row of [conceptTable] (the concept closure table, one row per concept/ancestor pair) matches
 * [node]: the concept or its descendants when [node] has an entailment, otherwise the concept itself.
 */
internal fun conceptMatchSql(conceptTable: String, node: Node, operator: String = "="): String {
  val iri = node.iri
  val selfValue =
    if (node.entails != Entail.descendantsOf && node.entails != Entail.ancestorsOf && node.entails != Entail.descendantsOrSelfOf
      && node.entails != Entail.memberOf) 1 else 0
  // the literal's line indentation is kept as it was, so the generated SQL text is unchanged
  return if (selfValue == 0) "$conceptTable.parent $operator ${quoteSqlString(iri)}"
  else """(
        $conceptTable.parent $operator ${quoteSqlString(iri)}
        AND $conceptTable.self = $selfValue
      )
      """.trimIndent()
}

/**
 * The concept in [column] matches one of [values] (see [conceptMatchSql]): a semi-join to the concept closure table
 * rather than a join. A join adds one row per matching ancestor, so a concept under two of the values repeats the
 * row (and the step then needs DISTINCT), and it makes MySQL plan the closure table as part of the join order; with
 * IN, MySQL expands the value set once, deduplicated, and probes it.
 */
class MySQLConceptInWhere(
  val column: String,
  val values: List<Node>,
  val conceptTable: String,
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val property: String? = null
  override val sqlTemplate: String
    get() {
      val alias = "value_set"
      val matches = values.joinToString(" OR ", prefix = "(", postfix = ")") { conceptMatchSql(alias, it) }
      return "$column IN (\n    SELECT $alias.im1dbid FROM $conceptTable $alias\n    WHERE $matches\n  )"
    }
}

/**
 * The concept in [column] is none of the excluded [values] (`is` entries with `exclude: true`). It is a NOT EXISTS
 * lookup rather than a join to the concept table, so a row with no concept recorded (NULL [column]) is kept, and the
 * concept's other ancestors cannot satisfy it.
 */
class MySQLConceptNotInWhere(
  val column: String,
  val values: List<Node>,
  val conceptTable: String,
  override val args: Map<String, String>? = null,
  override var and: MutableList<MySQLWhere>? = null,
  override var or: MutableList<MySQLWhere>? = null,
  override val not: Boolean? = false,
  override val table: String? = null,
) : MySQLWhere {
  override val property: String? = null
  override val sqlTemplate: String
    get() {
      val alias = "excluded_concept"
      val matches = values.joinToString(" OR ", prefix = "(", postfix = ")") { conceptMatchSql(alias, it) }
      return "NOT EXISTS (\n    SELECT 1 FROM $conceptTable $alias\n    WHERE $alias.im1dbid = $column AND $matches\n  )"
    }
}
