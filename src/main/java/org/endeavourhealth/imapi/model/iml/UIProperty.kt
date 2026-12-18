package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef

class UIProperty {
  var iri: String? = null
    private set
  var name: String? = null
    private set
  var propertyType: String? = null
    private set
  var valueType: String? = null
    private set
  var valueTypeName: String? = null
    private set
  var maxCount: Int = 0
    private set
  var intervalUnitIri: String? = null
    private set
  var intervalUnitOptions: MutableList<TTIriRef>? = null
    private set
  var unitIri: String? = null
    private set
  var unitOptions: MutableList<TTIriRef>? = null
    private set
  var operatorIri: String? = null
    private set
  var operatorOptions: MutableList<String>? = null
    private set
  var qualifierOptions: MutableList<TTIriRef>? = null
    private set
  var setMemberCount: Int? = null
    private set

  fun setIri(iri: String?): UIProperty {
    this.iri = iri
    return this
  }

  fun setName(name: String?): UIProperty {
    this.name = name
    return this
  }

  fun setPropertyType(propertyType: String?): UIProperty {
    this.propertyType = propertyType
    return this
  }

  fun setValueType(valueType: String?): UIProperty {
    this.valueType = valueType
    return this
  }

  fun setMaxCount(maxCount: Int): UIProperty {
    this.maxCount = maxCount
    return this
  }


  fun setIntervalUnitIri(intervalUnitIri: String?): UIProperty {
    this.intervalUnitIri = intervalUnitIri
    return this
  }

  fun setIntervalUnitOptions(intervalUnitOptions: MutableList<TTIriRef>?): UIProperty {
    this.intervalUnitOptions = intervalUnitOptions
    return this
  }

  fun setUnitIri(unitIri: String?): UIProperty {
    this.unitIri = unitIri
    return this
  }

  fun setUnitOptions(unitOptions: MutableList<TTIriRef>?): UIProperty {
    this.unitOptions = unitOptions
    return this
  }

  fun setOperatorIri(operatorIri: String?): UIProperty {
    this.operatorIri = operatorIri
    return this
  }

  fun setOperatorOptions(operatorOptions: MutableList<String>?): UIProperty {
    this.operatorOptions = operatorOptions
    return this
  }

  fun setQualifierOptions(qualifierOptions: MutableList<TTIriRef>?): UIProperty {
    this.qualifierOptions = qualifierOptions
    return this
  }

  fun setSetMemberCount(setMemberCount: Int?): UIProperty {
    this.setMemberCount = setMemberCount
    return this
  }

  fun setValueTypeName(valueTypeName: String?): UIProperty {
    this.valueTypeName = valueTypeName
    return this
  }

  fun addQualifierOption(iri: String?, name: String?): UIProperty {
    if (this.qualifierOptions == null) {
      this.qualifierOptions = mutableListOf()
    }
    this.qualifierOptions?.add(TTIriRef(iri, name))
    return this
  }
}
