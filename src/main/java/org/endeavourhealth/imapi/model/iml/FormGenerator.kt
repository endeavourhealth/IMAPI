package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import com.fasterxml.jackson.annotation.JsonSetter
import com.fasterxml.jackson.core.JsonProcessingException
import org.endeavourhealth.imapi.logic.CachedObjectMapper
import org.endeavourhealth.imapi.model.tripletree.TTContext
import org.endeavourhealth.imapi.model.tripletree.TTEntity
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

@JsonPropertyOrder(
  "iri",
  "status",
  "label",
  "comment",
  "targetShape",
  "type",
  "isContainedIn",
  "subClassOf",
  "group",
  "scheme"
)
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
class FormGenerator {
  var iri: String? = null
    private set
  var status: TTIriRef? = null
    private set
  var scheme: TTIriRef? = null
    private set
  var label: String? = null
    private set
  var comment: String? = null
    private set
  var type: MutableList<TTIriRef>? = null
    private set
  var targetShape: TTIriRef? = null
    private set
  var isContainedIn: MutableList<TTEntity>? = null
    private set
  var subClassOf: MutableList<TTIriRef>? = null
    private set
  var property: MutableList<PropertyShape>? = null
    private set

  fun setIri(iri: String?): FormGenerator {
    this.iri = iri
    return this
  }

  @JsonSetter
  fun setStatus(status: TTIriRef?): FormGenerator {
    this.status = status
    return this
  }

  @JsonSetter
  fun setScheme(scheme: TTIriRef?): FormGenerator {
    this.scheme = scheme
    return this
  }

  fun setType(type: MutableList<TTIriRef>?): FormGenerator {
    this.type = type
    return this
  }

  fun setIsContainedIn(isContainedIn: MutableList<TTEntity>?): FormGenerator {
    this.isContainedIn = isContainedIn
    return this
  }

  fun setSubClassOf(subClassOf: MutableList<TTIriRef>?): FormGenerator {
    this.subClassOf = subClassOf
    return this
  }

  fun setLabel(label: String?): FormGenerator {
    this.label = label
    return this
  }

  fun setComment(comment: String?): FormGenerator {
    this.comment = comment
    return this
  }

  @JsonSetter
  fun setTargetShape(targetShape: TTIriRef?): FormGenerator {
    this.targetShape = targetShape
    return this
  }

  @JsonSetter
  fun setProperty(property: MutableList<PropertyShape>?): FormGenerator {
    this.property = property
    return this
  }

  fun addProperty(property: PropertyShape): FormGenerator {
    if (null == this.property) this.property = mutableListOf()
    this.property?.add(property)
    return this
  }

  @JsonIgnore
  fun property(builder: Consumer<PropertyShape>): FormGenerator {
    val property = PropertyShape()
    this.addProperty(property)
    builder.accept(property)
    return this
  }

  @JsonIgnore
  @Throws(JsonProcessingException::class)
  fun asJson(): String? {
    CachedObjectMapper().use { om ->
      om.setSerializationInclusion(JsonInclude.Include.NON_NULL)
      om.setSerializationInclusion(JsonInclude.Include.NON_EMPTY)
      om.setSerializationInclusion(JsonInclude.Include.NON_DEFAULT)
      return om.writerWithDefaultPrettyPrinter().withAttribute(TTContext.OUTPUT_CONTEXT, true).writeValueAsString(this)
    }
  }
}
