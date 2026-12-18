package org.endeavourhealth.imapi.model.iml

import java.util.function.Consumer

class ParameterTemplate : Entity() {
  var label: String? = null
    private set
  var order: Int? = null
    private set
  var valueTemplate: MutableList<ValueTemplate>? = null
    private set

  fun setOrder(order: Int?): ParameterTemplate {
    this.order = order
    return this
  }

  fun setLabel(label: String?): ParameterTemplate {
    this.label = label
    return this
  }

  fun setValueTemplate(valueTemplate: MutableList<ValueTemplate>?): ParameterTemplate {
    this.valueTemplate = valueTemplate
    return this
  }

  fun addValueTemplate(valueTemplate: ValueTemplate): ParameterTemplate {
    if (this.valueTemplate == null) {
      this.valueTemplate = mutableListOf()
    }
    this.valueTemplate?.add(valueTemplate)
    return this
  }

  fun valueTemplate(builder: Consumer<ValueTemplate?>): ParameterTemplate {
    val valueTemplate = ValueTemplate()
    addValueTemplate(valueTemplate)
    builder.accept(valueTemplate)
    return this
  }
}
