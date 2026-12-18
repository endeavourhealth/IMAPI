package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

@JsonPropertyOrder("iri", "name", "property", "pattern", "intervalUnit", "qualifier")
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
class PropertyRange : TTIriRef() {
  var type: TTIriRef? = null
    private set
  var pattern: String? = null
    private set
  var intervalUnit: TTIriRef? = null
    private set
  var qualifier: MutableList<PropertyRange>? = null
    private set
  var units: TTIriRef? = null
    private set
  var operator: TTIriRef? = null
    private set
  var isRelativeValue = false
    private set

  fun setRelativeValue(relativeValue: Boolean): PropertyRange {
    isRelativeValue = relativeValue
    return this
  }

  fun setUnits(units: TTIriRef?): PropertyRange {
    this.units = units
    return this
  }

  fun setOperator(operator: TTIriRef?): PropertyRange {
    this.operator = operator
    return this
  }

  fun setType(type: TTIriRef?): PropertyRange {
    this.type = type
    return this
  }

  fun setQualifier(qualifier: MutableList<PropertyRange>?): PropertyRange {
    this.qualifier = qualifier
    return this
  }

  fun addQualifier(qualifier: PropertyRange): PropertyRange {
    if (this.qualifier == null) {
      this.qualifier = mutableListOf()
    }
    this.qualifier?.add(qualifier)
    return this
  }

  fun qualifier(builder: Consumer<PropertyRange>): PropertyRange {
    val qualifier = PropertyRange()
    addQualifier(qualifier)
    builder.accept(qualifier)
    return this
  }

  override fun setIri(iri: String?): PropertyRange {
    super.setIri(iri)
    return this
  }

  override fun setName(name: String?): PropertyRange {
    super.setName(name)
    return this
  }

  fun setPattern(pattern: String?): PropertyRange {
    this.pattern = pattern
    return this
  }

  fun setIntervalUnit(intervalUnit: TTIriRef?): PropertyRange {
    this.intervalUnit = intervalUnit
    return this
  }
}
