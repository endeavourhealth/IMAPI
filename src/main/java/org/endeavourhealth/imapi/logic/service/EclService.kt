package org.endeavourhealth.imapi.logic.service

import com.fasterxml.jackson.databind.JsonNode
import org.endeavourhealth.imapi.dataaccess.QueryRepository
import org.endeavourhealth.imapi.dataaccess.SetRepository
import org.endeavourhealth.imapi.logic.reasoner.MembersToEcl
import org.endeavourhealth.imapi.logic.reasoner.SetMemberGenerator
import org.endeavourhealth.imapi.model.iml.Concept
import org.endeavourhealth.imapi.model.iml.Page
import org.endeavourhealth.imapi.model.imq.*
import org.endeavourhealth.imapi.model.requests.QueryRequest
import org.endeavourhealth.imapi.model.responses.SearchResponse
import org.endeavourhealth.imapi.model.search.SearchResultSummary
import org.endeavourhealth.imapi.queryengine.QueryDescriptor
import org.endeavourhealth.imapi.queryengine.SparqlOptimizer
import org.endeavourhealth.imapi.transforms.ECLToIMQ
import org.endeavourhealth.imapi.transforms.IMQToECL
import org.springframework.stereotype.Component
import java.util.stream.Collectors

@Component
class EclService {
  private val setRepository = SetRepository()

  fun validateModelFromQuery(eclQuery: ECLQueryRequest): ECLQueryRequest {
    eclQuery.status = ECLQueryValidator().validateQuery(eclQuery.getQuery(), ValidationLevel.ECL)
    return eclQuery
  }


  fun validateModelFromECL(eclQuery: ECLQueryRequest): ECLQueryRequest {
    try {
      getQueryFromECL(eclQuery)
      validateModelFromQuery(eclQuery)
      if (!eclQuery.status.isValid) {
        IMQToECL().getECLFromQuery(eclQuery)
      }
      return eclQuery
    } catch (e: Exception) {
      val eclStatus = ECLStatus()
      eclStatus.isValid = false
      eclStatus.setMessage(e.message)
      eclQuery.setStatus(eclStatus)
      return eclQuery
    }
  }


  @Throws(QueryException::class)
  fun getEcl(inferred: ECLQueryRequest): String? {
    val eclQueryRequest = ECLQueryRequest()
    eclQueryRequest.setShowNames(true)
    eclQueryRequest.query = inferred.query
    IMQToECL().getECLFromQuery(eclQueryRequest)
    return eclQueryRequest.ecl
  }

  @Throws(QueryException::class)
  fun
    getEclSearchTotalCount(request: ECLQueryRequest): Int {
    return setRepository.getSetExpansionTotalCount(request.query, request.statusFilter,request.schemeFilter,request.isIncludeInactive)
  }

  @Throws(QueryException::class)
  fun evaluateECLQuery(request: ECLQueryRequest): MutableSet<Concept> {
    return setRepository.getSetExpansionFromQuery(
      request.query,
      request.statusFilter,
      request.schemeFilter,
      request.isIncludeInactive,
      Page()
        .setPageNumber(request.page)
        .setPageSize(request.size)
    )
  }

  @Throws(QueryException::class)
  fun eclSearch(request: ECLQueryRequest): SearchResponse {
    var schemes= SetMemberGenerator.getSchemesFromQuery(request.query)
    if (schemes.isNotEmpty())
      request.schemeFilter = schemes
    SparqlOptimizer().optimizeQuery(request.query)
    var totalCount = getEclSearchTotalCount(request)
    val evaluated = evaluateECLQuery(request)
    val evaluatedAsSummary = evaluated
      .map { concept ->
        SearchResultSummary()
          .setIri(concept.iri)
          .setName(concept.name)
          .setCode(concept.code)
          .setScheme(concept.scheme)
          .setStatus(concept.status)
          .setType(concept.type)
      }.toMutableList()
    val result = SearchResponse()
    result.setEntities(evaluatedAsSummary)
    result.setTotalCount(totalCount)
    result.setPage(request.page)
    return result
  }

  @Throws(QueryException::class)
  fun getECLFromQuery(eclQuery: ECLQueryRequest): ECLQueryRequest {
    try {
      QueryDescriptor().describeQuery(eclQuery.query, DisplayMode.ORIGINAL)
      IMQToECL().getECLFromQuery(eclQuery)
    } catch (e: Exception) {
      throw QueryException(e.message, e)
    }
    return eclQuery
  }


  fun getQueryFromECL(eclQuery: ECLQueryRequest): ECLQueryRequest {
    val ecl = eclQuery.ecl
    if (ecl == null || ecl.isEmpty()) return eclQuery
    ECLToIMQ().getQueryFromECL(eclQuery, true)
    val query = eclQuery.query
    if (query != null && !query.isInvalid) {
      try {
        QueryDescriptor().describeQuery(query, DisplayMode.ORIGINAL)
      } catch (e: Exception) {
        eclQuery.status.isValid = false
        eclQuery.status.setMessage(e.message)
      }
    }
    return eclQuery
  }

  @Throws(QueryException::class)
  fun validateEcl(eclQuery: ECLQueryRequest): ECLQueryRequest {
    val ecl = eclQuery.ecl
    if (ecl == null || ecl.isEmpty()) return eclQuery
    try {
      ECLToIMQ().getQueryFromECL(eclQuery, true)
      QueryDescriptor().describeQuery(eclQuery.query, DisplayMode.ORIGINAL)
    } catch (e: Exception) {
      val eclStatus = ECLStatus()
      eclStatus.isValid = false
      eclStatus.setMessage(e.message)
      eclQuery.setStatus(eclStatus)
      return eclQuery
    }
    return eclQuery
  }

  fun getEclFromEcl(eclQuery: ECLQueryRequest): ECLQueryRequest {
    val ecl = eclQuery.ecl
    if (ecl == null || ecl.isEmpty()) return eclQuery
    ECLToIMQ().getQueryFromECL(eclQuery, true)
    IMQToECL().getECLFromQuery(eclQuery)
    return eclQuery
  }

  fun getEclFromMembers(iri: String?): String? {
    val ecl = MembersToEcl().getEclFromMembers(iri)
    return ecl
  }


  fun removeDuplicates(query: Query) {
    if (query.and!=null){
      for (and in query.and){
        removeDuplicates(and)
      }
    }
    if (query.or != null) {
      val included: MutableSet<String> = mutableSetOf()
      var i = 0
      while (i < query.or.size) {
        if (query.or[i].where!= null) {
          val results= QueryRepository().getEntitiesFromEclQuery(query.or[i])
          if (results.isNotEmpty()){
            included.addAll(results)
          }
          i++
          continue
        }
        val entails = query.or[i].`is`.entails
        if (isSubset(entails,query.or[i].`is`.iri,included)){
          query.or.removeAt(i)
        } else {
          i++
        }
      }
      included.clear()
      i = query.or.size-1
      while (i >-1) {
        val entails = query.or[i].`is`.entails
        if (query.or[i].where!= null) {
          i--;
          continue
        }
        if (isSubset(entails,query.or[i].`is`.iri,included)){
          query.or.removeAt(i)
        }
        i--;
      }
    }
  }


  private fun isSubset(entails: Entail?, iri:String, includes: MutableSet<String>): Boolean{
    if (entails==Entail.descendantsOf) {
      val descendants = setRepository.getDescendants(iri);
      if (includes.isNotEmpty() &&includes.containsAll(descendants))
        return true;
      else includes.addAll(descendants);
      return false;
    }
    else if (entails==Entail.descendantsOrSelfOf) {
      val descendants = setRepository.getDescendantsOrSelf(iri);
      if (includes.isNotEmpty() &&includes.containsAll(descendants))
        return true;
      else includes.addAll(descendants);
      return false;
    }
    else if (entails== null) {
      if (includes.isNotEmpty()&&includes.contains(iri))
        return true;
      else includes.add(iri);
      return false;
    }
    return false;
  }

  fun removeSubsumedClauses(query: Query) :Query {
    val members: MutableSet<Concept> =setRepository.getMembersFromDefinition(query,null)
    val memberIris= members.stream().map { c->c.iri }.collect(Collectors.toSet())
    if (query.or != null) {
      var i = 0
      while (i < query.or.size) {
        if (isSubsumed(query.or[i].`is`.iri,memberIris))
          query.or.removeAt(i)
        else
          i++
      }
    }
    return query
  }

  private fun isSubsumed(iri: String, memberIris: MutableSet<String>): Boolean {
    return setRepository.isSubsumedBy(iri,memberIris)
  }


}
