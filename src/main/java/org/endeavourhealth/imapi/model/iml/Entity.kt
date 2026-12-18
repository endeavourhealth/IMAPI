package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import com.fasterxml.jackson.annotation.JsonSetter
import org.endeavourhealth.imapi.model.tripletree.TTEntity
import org.endeavourhealth.imapi.model.tripletree.TTIriRef

@JsonPropertyOrder("iri", "label", "type", "comment", "status", "scheme", "isContainedIn", "subClassOf")
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
open class Entity {
  var iri: String? = null
    private set
  var type: MutableSet<TTIriRef>? = null
    private set
  var name: String? = null
    private set
  var description: String? = null
    private set
  var isContainedIn: MutableSet<TTEntity>? = null
    private set
  var status: TTIriRef? = null
    private set
  var scheme: TTIriRef? = null
    private set

  open fun setIri(iri: String): Entity {
    this.iri = iri
    return this
  }

  fun setType(type: MutableSet<TTIriRef>?): Entity {
    this.type = type
    return this
  }

  fun addType(newType: TTIriRef): Entity {
    if (type == null) type = hashSetOf()
    type?.add(newType)
    return this
  }

  open fun setName(name: String?): Entity {
    this.name = name
    return this
  }

  open fun setDescription(description: String?): Entity {
    this.description = description
    return this
  }

  open fun setIsContainedIn(isContainedIn: MutableSet<TTEntity>?): Entity {
    this.isContainedIn = isContainedIn
    return this
  }

  fun addIsContainedIn(folder: TTEntity): Entity {
    if (this.isContainedIn == null) this.isContainedIn = hashSetOf()
    this.isContainedIn?.add(folder)
    return this
  }

  @JsonSetter
  fun setStatus(status: TTIriRef?): Entity {
    this.status = status
    return this
  }

  @JsonSetter
  open fun setScheme(scheme: TTIriRef?): Entity {
    this.scheme = scheme
    return this
  }
}
