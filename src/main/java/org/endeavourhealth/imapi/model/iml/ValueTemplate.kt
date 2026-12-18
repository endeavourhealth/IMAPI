package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef

class ValueTemplate : Entity() {
  var parameter: String? = null
    private set
  var order: Int? = null
    private set
  var label: String? = null
    private set
  var valueType: TTIriRef? = null
    private set
  var defaultValue: Any? = null
    private set
  var valueOption: MutableList<Any>? = null
    private set

  fun setValueType(valueType: TTIriRef?): ValueTemplate {
    this.valueType = valueType
    return this
  }

  fun setValueOption(valueOption: MutableList<Any>?): ValueTemplate {
    this.valueOption = valueOption
    return this
  }

  fun setParameter(parameter: String?): ValueTemplate {
    this.parameter = parameter
    return this
  }

  fun addValueOption(valueOption: Any): ValueTemplate {
    if (this.valueOption == null) {
      this.valueOption = mutableListOf()
    }
    this.valueOption?.add(valueOption)
    return this
  }

  fun setOrder(order: Int?): ValueTemplate {
    this.order = order
    return this
  }

  fun setLabel(label: String?): ValueTemplate {
    this.label = label
    return this
  }

  fun setDefaultValue(defaultValue: Any?): ValueTemplate {
    this.defaultValue = defaultValue
    return this
  }
}
