package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import org.endeavourhealth.imapi.model.tripletree.TTIriRef

@JsonPropertyOrder("name", "cohort", "query", "outputDefinition", "successAction", "iri", "query")
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
class Indicator : TTIriRef() {
  var isSubIndicatorOf: MutableList<TTIriRef>? = null
    private set
  var numerator: TTIriRef? = null
    private set
  var dataset: TTIriRef? = null
    private set
  val actionIfFalse: MutableList<TTIriRef>? = null
  val actionIfTrue: MutableList<TTIriRef>? = null
  var denominator: TTIriRef? = null
    private set

  fun setDataset(dataset: TTIriRef?): Indicator {
    this.dataset = dataset
    return this
  }

  fun setDenominator(denominator: TTIriRef?): Indicator {
    this.denominator = denominator
    return this
  }

  fun setnumerator(numerator: TTIriRef?): Indicator {
    this.numerator = numerator
    return this
  }

  fun setIsSubIndicatorOf(isSubIndicatorOf: MutableList<TTIriRef>?): Indicator {
    this.isSubIndicatorOf = isSubIndicatorOf
    return this
  }

  fun addSubIndicatorOf(indicator: TTIriRef): Indicator {
    if (this.isSubIndicatorOf == null) {
      this.isSubIndicatorOf = mutableListOf()
    }
    this.isSubIndicatorOf?.add(indicator)
    return this
  }
}
