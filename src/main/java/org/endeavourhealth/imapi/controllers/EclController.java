package org.endeavourhealth.imapi.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.endeavourhealth.imapi.logic.service.ConceptService;
import org.endeavourhealth.imapi.logic.service.EclService;
import org.endeavourhealth.imapi.model.customexceptions.EclFormatException;
import org.endeavourhealth.imapi.model.imq.Query;
import org.endeavourhealth.imapi.utility.MetricsHelper;
import org.endeavourhealth.imapi.utility.MetricsTimer;
import org.endeavourhealth.imapi.model.imq.ECLQueryRequest;
import org.endeavourhealth.imapi.model.imq.QueryException;
import org.endeavourhealth.imapi.model.responses.SearchResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.annotation.RequestScope;

import java.io.IOException;
import java.util.Set;
import java.util.UnknownFormatConversionException;

@RestController
@RequestMapping("api/ecl/protected")
@CrossOrigin(origins = "*")
@Tag(name = "Ecl Controller", description = "Controller to handle ECL-related requests")
@RequestScope
@Slf4j
public class EclController {

  private final EclService eclService = new EclService();
  private final ConceptService conceptService = new ConceptService();

  @PostMapping("/ecl")
  @Operation(
    summary = "Retrieve ECL string",
    description = "Generates an ECL string from the provided IMQ Query object"
  )
  public ResponseEntity<String> getEcl(HttpServletRequest request, @RequestBody ECLQueryRequest inferred) throws QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("ECL.Ecl.POST")) {
      log.debug("getEcl");
      return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(eclService.getEcl(inferred));
    }
  }

  @PostMapping(value = "/eclSearch", consumes = "application/json", produces = "application/json")
  @Operation(
    summary = "Execute an ECL search",
    description = "Performs a search for entities based on the provided ECL string query"
  )
  public SearchResponse eclSearch(
    HttpServletRequest request,
    @RequestBody ECLQueryRequest eclSearchRequest
  ) throws EclFormatException, QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("ECL.EclSearch.POST")) {
      log.debug("eclSearch");
      return eclService.eclSearch(eclSearchRequest);
    } catch (UnknownFormatConversionException ex) {
      throw new EclFormatException("Invalid ECL format", ex);
    }
  }

  @PostMapping("/eclFromQuery")
  public ECLQueryRequest getECLFromQuery(
    HttpServletRequest request,
    @RequestBody ECLQueryRequest eclQueryRequest
  ) throws QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.EclFromQuery.POST")) {
      log.debug("getEclFromQuery");
      return eclService.getECLFromQuery(eclQueryRequest);
    }
  }

  @PostMapping("/validateModelFromQuery")
  public ECLQueryRequest validateModelFromQuery(
    HttpServletRequest request,
    @RequestBody ECLQueryRequest eclQueryRequest
  ) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.ValidateModelFromQuery.POST")) {
      log.debug("validatesEclQuerymodel");
      return eclService.validateModelFromQuery(eclQueryRequest);
    }
  }


  @PostMapping("/validateModelFromECL")
  public ECLQueryRequest validateModelFromEcl(HttpServletRequest request, @RequestBody ECLQueryRequest eclQueryRequest) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.ValidateModelFromECL.POST")) {
      log.debug("validatesModelFromECL");
      return eclService.validateModelFromECL(eclQueryRequest);
    }
  }

  @PostMapping(value = "/queryFromEcl", consumes = "application/json", produces = "application/json")
  @Operation(
    summary = "Convert ECL to Query",
    description = "Transforms a provided ECL string into an IM Query object"
  )
  public ECLQueryRequest getQueryFromECL(HttpServletRequest request, @RequestBody ECLQueryRequest eclQueryRequest) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.QueryFromEcl.POST")) {
      log.debug("getQueryFromEcl");
      return eclService.getQueryFromECL(eclQueryRequest);
    }
  }

  @PostMapping(value = "/eclFromEcl", consumes = "application/json", produces = "application/json")
  @Operation(
    summary = "Convert ECL to ECL with names",
    description = "Transforms a provided ECL string into an IM Query object"
  )
  public ECLQueryRequest getEclFromEcl(
    HttpServletRequest request,
    @RequestBody ECLQueryRequest eclQueryRequest
  ) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.EclWithNames.POST")) {
      log.debug("getEcl from ecl");
      return eclService.getEclFromEcl(eclQueryRequest);
    }
  }

  @PostMapping(value = "/validateEcl", consumes = "application/json", produces = "application/json")
  @Operation(
    summary = "Validate ECL format",
    description = "Checks if the provided ECL string is valid"
  )
  public ECLQueryRequest validateEcl(
    HttpServletRequest request,
    @RequestBody ECLQueryRequest eclQueryRequest
  ) throws QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.ValidateEcl.POST")) {
      log.debug("validatesEcl");
      return eclService.validateEcl(eclQueryRequest);
    }
  }

  @GetMapping(value = "/propertiesForDomains")
  @Operation(summary = "Get top level properties for an entity as a tree node", description = "Finds the highest parent (superior) properties for an entity and returns then in a tree node format for use in a hierarchy tree")
  public Set<String> getPropertiesForDomains(
    HttpServletRequest request,
    @RequestParam(name = "conceptIri") Set<String> iris
  ) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.Entity.propertiesForDomains.GET")) {
      log.debug("getPropertiesForDomains");
      return conceptService.getPropertiesForDomains(iris);
    }
  }


  @GetMapping(value = "/isValidPropertyForDomains")
  @Operation(summary = "Check if a property is valid for a list of domains")
  public Boolean isValidPropertyForDomains(
    @RequestParam(name = "propertyIri") String propertyIri,
    @RequestParam(name = "conceptIris") Set<String> iris
  ) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.Entity.isValidPropertyForDomains.GET")) {
      log.debug("isValidPropertyForDomains");
      return conceptService.isValidPropertyForDomains(propertyIri, iris);
    }
  }

  @GetMapping(value = "/rangesForProperty")
  @Operation(summary = "Get top level property ranges for an entity as a tree node", description = "Finds the highest parent (superior) property value for an entity and returns then in a tree node format for use in a hierarchy tree")
  public Set<String> getRangesForProperty(
    HttpServletRequest request,
    @RequestParam(name = "propertyIri") String iri
  ) {
    try (MetricsTimer t = MetricsHelper.recordTime("API.Entity.rangesForProperty.GET")) {
      log.debug("getRangesForProperty");
      return conceptService.getRangesForProperty(iri);
    }
  }
  @GetMapping(value = "/protected/eclfrommembers")
  @Operation(summary = "Compare two sets", description = "Compares two sets identified by the provided IRIs and returns their differences.")
  public String getEclFromMembers(
    HttpServletRequest request,
    @RequestParam(name = "iri") String iri) throws IOException, QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("API.Entity.EclFromMembers.GET")) {
      log.debug("getEclFromMebers");
      return eclService.getEclFromMembers(iri);
    }
  }

  @PostMapping(value = "/removeDuplicateClauses", consumes = "application/json", produces = "application/json")
  @Operation(
    summary = "remove redundant nodes",
    description = "simplifies query ors to query is/in if possible"
  )
  public Query removeDuplicateClauses(
    HttpServletRequest request,
    @RequestBody Query query
  ) throws QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.OptimiseOrs.POST")) {
      log.debug("remove duplicate clauses");
      eclService.removeDuplicates(query);
      return query;
    }
  }
  @PostMapping(value = "/removeSubsumedClauses", consumes = "application/json", produces = "application/json")
  @Operation(
    summary = "remove subsumed members",
    description = "simplifies query ors to query is/in if possible"
  )
  public Query removeSubsumedClauses(
    HttpServletRequest request,
    @RequestBody Query query
  ) throws QueryException {
    try (MetricsTimer t = MetricsHelper.recordTime("API.ECL.OptimiseOrs.POST")) {
      log.debug("remove subsumed clauses");
      eclService.removeSubsumedClauses(query);
      return query;
    }
  }


}
