package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

class FunctionTemplate : Entity() {
  var function: TTIriRef? = null
    private set
  var parameterTemplate: MutableList<ParameterTemplate>? = null
    private set

  fun setFunction(function: TTIriRef?): FunctionTemplate {
    this.function = function
    return this
  }

  fun setParameterTemplate(parameterTemplate: MutableList<ParameterTemplate>?): FunctionTemplate {
    this.parameterTemplate = parameterTemplate
    return this
  }

  fun addParameter(parameter: ParameterTemplate): FunctionTemplate {
    if (this.parameterTemplate == null) {
      this.parameterTemplate = mutableListOf()
    }
    this.parameterTemplate?.add(parameter)
    return this
  }

  fun parameter(builder: Consumer<ParameterTemplate>): FunctionTemplate {
    val parameter = ParameterTemplate()
    addParameter(parameter)
    builder.accept(parameter)
    return this
  }
}
