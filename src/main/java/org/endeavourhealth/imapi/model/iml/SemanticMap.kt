package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef

class SemanticMap : TTIriRef() {
  var defaultText: String? = null
    private set
  var defaultValue: Double? = null
    private set
  var sourceType: TTIriRef? = null
    private set
  var entries: MutableList<SemanticMapEntry>? = null
    private set
  var sourceEntityProperty: TTIriRef? = null
    private set
  var sourceValueProperty: TTIriRef? = null
    private set
  var function: TTIriRef? = null
    private set

  fun setFunction(function: TTIriRef?): SemanticMap {
    this.function = function
    return this
  }

  fun setSourceEntityProperty(sourceEntityProperty: TTIriRef?): SemanticMap {
    this.sourceEntityProperty = sourceEntityProperty
    return this
  }

  fun setSourceValueProperty(sourceValueProperty: TTIriRef?): SemanticMap {
    this.sourceValueProperty = sourceValueProperty
    return this
  }

  fun setSourceType(sourceType: TTIriRef?): SemanticMap {
    this.sourceType = sourceType
    return this
  }

  fun setDefaultText(defaultText: String?): SemanticMap {
    this.defaultText = defaultText
    return this
  }

  fun setDefaultValue(defaultValue: Double?): SemanticMap {
    this.defaultValue = defaultValue
    return this
  }

  fun setEntries(entries: MutableList<SemanticMapEntry>?): SemanticMap {
    this.entries = entries
    return this
  }

  fun addEntry(entry: SemanticMapEntry): SemanticMap {
    if (this.entries == null) this.entries = mutableListOf()
    this.entries?.add(entry)
    return this
  }
}
