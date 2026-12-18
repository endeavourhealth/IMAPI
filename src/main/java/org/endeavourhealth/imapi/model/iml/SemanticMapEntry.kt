package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef

class SemanticMapEntry : TTIriRef() {
  var sourceEntity: TTIriRef? = null
    private set
  var rangeFrom: Double? = null
    private set
  var rangeTo: Double? = null
    private set
  var targetText: String? = null
    private set
  var targetValue: Double? = null
    private set
  var order: Int? = null
    private set

  fun setOrder(order: Int?): SemanticMapEntry {
    this.order = order
    return this
  }

  fun setSourceEntity(sourceEntity: TTIriRef?): SemanticMapEntry {
    this.sourceEntity = sourceEntity
    return this
  }

  fun setRangeFrom(rangeFrom: Double?): SemanticMapEntry {
    this.rangeFrom = rangeFrom
    return this
  }

  fun setRangeTo(rangeTo: Double?): SemanticMapEntry {
    this.rangeTo = rangeTo
    return this
  }

  fun setTargetText(targetText: String?): SemanticMapEntry {
    this.targetText = targetText
    return this
  }

  fun setTargetValue(targetValue: Double?): SemanticMapEntry {
    this.targetValue = targetValue
    return this
  }
}
