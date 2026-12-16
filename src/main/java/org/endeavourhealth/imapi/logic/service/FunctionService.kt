package org.endeavourhealth.imapi.logic.service

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import org.endeavourhealth.imapi.errorhandling.UserNotFoundException
import org.endeavourhealth.imapi.logic.CachedObjectMapper
import org.endeavourhealth.imapi.model.EntityReferenceNode
import org.endeavourhealth.imapi.model.imq.Argument
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import org.endeavourhealth.imapi.vocabulary.*

class FunctionService {
  private val entityService = EntityService()
  private val securityService = SecurityService()

  @Throws(JsonProcessingException::class, UserNotFoundException::class)
  fun callFunction(iri: String, arguments: MutableList<Argument>?): JsonNode? {
    return when (IM_FUNCTION.from(iri)) {
      IM_FUNCTION.LOCAL_NAME_RETRIEVER -> getLocalName(arguments)
      IM_FUNCTION.GET_ADDITIONAL_ALLOWABLE_TYPES -> getAdditionalAllowableTypes(arguments)
      IM_FUNCTION.GET_LOGIC_OPTIONS -> this.getLogicOptions()
      IM_FUNCTION.GET_SET_EDITOR_IRI_SCHEMES -> this.getSetEditorIriSchemes()
      IM_FUNCTION.IM1_SCHEME_OPTIONS -> this.getIM1SchemeOptions()
      IM_FUNCTION.SCHEME_FROM_IRI -> getSchemeFromIri(arguments)
      IM_FUNCTION.GET_USER_EDITABLE_SCHEMES -> getUserEditableSchemes()
      IM_FUNCTION.GET_MAP_TYPES -> this.getMapTypes()
      else -> throw IllegalArgumentException("No such function: $iri")
    }
  }

  private fun getLocalName(arguments: MutableList<Argument>?): JsonNode? {
    requireNotNull(arguments) { "No arguments, send json where/value pairs in request body" }
    var iri: String? = null
    var fieldName: String? = null
    for (arg in arguments) {
      requireNotNull(arg.parameter) { ONE_OR_MORE_ARGUMENTS_ARE_MISSING_PARAMETER_KEY }
      if (ENTITY_IRI == arg.parameter) iri = arg.valueVariable
      if ("fieldName" == arg.parameter) fieldName = arg.valueData
    }
    requireNotNull(iri) { NO_ENTITY_IRI_WHERE_IN_REQUEST_BODY }
    requireNotNull(fieldName) { "No 'fieldName' to return the local name in. e.g. \"fieldName\" : \"code\"" }
    CachedObjectMapper().use { om ->
      return om.createObjectNode().put(fieldName, iri.substring(iri.lastIndexOf("#") + 1))
    }
  }

  private fun getSchemeFromIri(arguments: MutableList<Argument>?): JsonNode? {
    requireNotNull(arguments) { "No arguments, send json where/value pairs in request body" }
    var iri: String? = null
    for (arg in arguments) {
      requireNotNull(arg.parameter) { ONE_OR_MORE_ARGUMENTS_ARE_MISSING_PARAMETER_KEY }
      if (ENTITY_IRI == arg.parameter) iri = arg.valueVariable
    }
    requireNotNull(iri) { NO_ENTITY_IRI_WHERE_IN_REQUEST_BODY }
    CachedObjectMapper().use { om ->
      val schemeIri = iri.substring(0, iri.lastIndexOf("#") + 1)
      val schemes: MutableList<EntityReferenceNode> =
        entityService.getImmediateChildren(IM.ROOT_NAMESPACE.toString(), mutableListOf(), 1, 1000, false)
      val schemesFiltered = schemes.filter { s -> s.iri == schemeIri }
      val schemesFilteredIriRef = schemesFiltered
        .map { s -> TTIriRef().setIri(s.iri).setName(s.name) }
      require(schemesFiltered.isNotEmpty()) { "Iri has invalid scheme" }
      return om.valueToTree(schemesFilteredIriRef)
    }
  }

  private fun getMapTypes(): JsonNode? {
    val results: MutableList<EntityReferenceNode> =
      entityService.getImmediateChildren(NAMESPACE.IM.toString() + "MapType", null, 1, 200, false)
    CachedObjectMapper().use { om ->
      val resultIris =
        results.map { t -> TTIriRef(t.iri, t.name) }
      return om.valueToTree(resultIris)
    }
  }

  private fun getAdditionalAllowableTypes(arguments: MutableList<Argument>?): JsonNode? {
    requireNotNull(arguments) { "No arguments, send json where/value pairs in request body" }
    var entityIri: String? = null
    for (arg in arguments) {
      requireNotNull(arg.parameter) { ONE_OR_MORE_ARGUMENTS_ARE_MISSING_PARAMETER_KEY }
      if (ENTITY_IRI == arg.parameter) entityIri = arg.valueIri.iri
    }
    requireNotNull(entityIri) { NO_ENTITY_IRI_WHERE_IN_REQUEST_BODY }
    val results: MutableList<EntityReferenceNode> =
      entityService.getImmediateChildren(IM.ENTITY_TYPES.toString(), null, 1, 200, false)
    CachedObjectMapper().use { om ->
      if (IM.CONCEPT.toString() == entityIri) {
        val finalEntityIri = entityIri
        val filteredResults = results.filter { t ->
          setOf(finalEntityIri, RDF.PROPERTY, SHACL.NODESHAPE).contains(t.iri)
        }
        val filteredResultsAsIri = filteredResults.map { t -> TTIriRef(t.iri, t.name) }
        return om.valueToTree(filteredResultsAsIri)
      } else {
        val finalEntityIri1 = entityIri
        val filteredResults =
          results.filter { t -> finalEntityIri1 == t.iri }
        val originalResultIri = filteredResults.map { t -> TTIriRef(t.iri, t.name) }
        return om.valueToTree(originalResultIri)
      }
    }
  }

  private fun getLogicOptions(): JsonNode? {
    CachedObjectMapper().use { om ->
      val iris: MutableSet<String> = VocabUtils.asHashSet(SHACL.AND, SHACL.OR, SHACL.NOT)
      val iriRefs: MutableSet<TTIriRef> = entityService.getNames(iris)
      val options: MutableList<TTIriRef> = iriRefs.toMutableList()
      return om.valueToTree(options)
    }
  }

  private fun getSetEditorIriSchemes(): JsonNode? {
    val results: MutableList<EntityReferenceNode> =
      entityService.getImmediateChildren(IM.ROOT_NAMESPACE.toString(), null, 1, 200, false)
    val resultsAsIri =
      results.map { r -> TTIriRef(r.iri, r.name) }
    CachedObjectMapper().use { om ->
      return om.valueToTree(resultsAsIri)
    }
  }

  @Throws(JsonProcessingException::class, UserNotFoundException::class)
  private fun getUserEditableSchemes(): JsonNode? {
    val results: MutableList<EntityReferenceNode> =
      entityService.getImmediateChildren(IM.ROOT_NAMESPACE.toString(), null, 1, 200, false)
    val resultsAsIri =
      results.map { r -> TTIriRef(r.iri, r.name) }
    val user = securityService.user
    val editableSchemes = resultsAsIri.filter { r ->
      user.namespaces.any { o -> o.iri?.asIri() == r }
    }
    CachedObjectMapper().use { om ->
      return om.valueToTree(editableSchemes)
    }
  }

  private fun getIM1SchemeOptions(): JsonNode? {
    val results: MutableList<String> = entityService.iM1SchemeOptions

    CachedObjectMapper().use { om ->
      return om.stringArrayToTree(results)
    }
  }

  companion object {
    const val ONE_OR_MORE_ARGUMENTS_ARE_MISSING_PARAMETER_KEY: String =
      "One or more arguments are missing parameter key"
    const val ENTITY_IRI: String = "entityIri"
    const val NO_ENTITY_IRI_WHERE_IN_REQUEST_BODY: String = "No entity iri where in request body"
  }
}
