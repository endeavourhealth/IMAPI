package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

class ParameterShape {
  var label: String? = null
    private set
  var type: TTIriRef? = null
    private set
  var parameterSubType: MutableList<TTIriRef>? = null
    private set

  fun setParameterSubType(parameterSubType: MutableList<TTIriRef>?): ParameterShape {
    this.parameterSubType = parameterSubType
    return this
  }

  fun addParameterSubType(parameterSubType: TTIriRef): ParameterShape {
    if (this.parameterSubType == null) {
      this.parameterSubType = mutableListOf()
    }
    this.parameterSubType?.add(parameterSubType)
    return this
  }

  fun parameterSubType(builder: Consumer<TTIriRef>): ParameterShape {
    val parameterSubType = TTIriRef()
    addParameterSubType(parameterSubType)
    builder.accept(parameterSubType)
    return this
  }

  fun setType(type: TTIriRef?): ParameterShape {
    this.type = type
    return this
  }

  fun setLabel(label: String?): ParameterShape {
    this.label = label
    return this
  }
}
