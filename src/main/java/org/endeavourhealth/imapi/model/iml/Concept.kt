package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.tripletree.TTIriRef

class Concept : Entity() {
  var code: String? = null
    private set
  var im1Id: String? = null
    private set
  var subClassOf: MutableSet<TTIriRef>? = null
    private set
  var matchedFrom: MutableSet<Concept>? = null
    private set
  var usage: Int? = null
    private set
  var codeId: String? = null
    private set
  var alternativeCode: String? = null
    private set
  var subsumed: Boolean? = null

  fun setAlternativeCode(alternativeCode: String?): Concept {
    this.alternativeCode = alternativeCode
    return this
  }

  fun setCodeId(codeId: String?): Concept {
    this.codeId = codeId
    return this
  }

  fun setSubClassOf(subClassOf: MutableSet<TTIriRef>?): Concept {
    this.subClassOf = subClassOf
    return this
  }

  fun addSubClassOf(superClass: TTIriRef): Concept {
    if (subClassOf == null) this.subClassOf = hashSetOf()
    subClassOf?.add(superClass)
    return this
  }

  override fun setIri(iri: String): Concept {
    super.setIri(iri)
    return this
  }

  fun setUsage(usage: Int?): Concept {
    this.usage = usage
    return this
  }

  override fun setName(name: String?): Concept {
    super.setName(name)
    return this
  }

  override fun setDescription(description: String?): Concept {
    super.setDescription(description)
    return this
  }

  fun setCode(code: String?): Concept {
    this.code = code
    return this
  }

  override fun setScheme(scheme: TTIriRef?): Concept {
    super.setScheme(scheme)
    return this
  }

  fun setMatchedFrom(matchedFrom: MutableSet<Concept>?): Concept {
    this.matchedFrom = matchedFrom
    return this
  }

  fun addMatchedFrom(legacy: Concept): Concept {
    if (this.matchedFrom == null) this.matchedFrom = hashSetOf()
    this.matchedFrom?.add(legacy)
    return this
  }

  fun setIm1Id(im1Id: String?) {
    this.im1Id = im1Id
  }
}
