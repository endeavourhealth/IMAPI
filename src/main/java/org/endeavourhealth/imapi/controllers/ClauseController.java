package org.endeavourhealth.imapi.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.endeavourhealth.imapi.logic.service.ClauseSearchService;
import org.endeavourhealth.imapi.model.customexceptions.OpenSearchException;
import org.endeavourhealth.imapi.model.search.ClauseKind;
import org.endeavourhealth.imapi.model.search.ClauseSearchResponse;
import org.endeavourhealth.imapi.utility.MetricsHelper;
import org.endeavourhealth.imapi.utility.MetricsTimer;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.annotation.RequestScope;

import java.util.List;

@RestController
@RequestMapping("api/clause")
@CrossOrigin(origins = "*")
@Tag(name = "ClauseController")
@RequestScope
@Slf4j
public class ClauseController {
  private final ClauseSearchService clauseSearchService = new ClauseSearchService();

  @GetMapping(value = "/public/search")
  @Operation(
    summary = "Search query clause candidates",
    description = "Returns ranked property, set and concept clause candidates for the text, grouped by kind, each with a ready made IMQ clause"
  )
  public ClauseSearchResponse search(
    @RequestParam(name = "term") String term,
    @RequestParam(name = "baseType", required = false) String baseType,
    @RequestParam(name = "kinds", required = false) List<ClauseKind> kinds,
    @RequestParam(name = "pageNumber", required = false, defaultValue = "1") int pageNumber,
    @RequestParam(name = "pageSize", required = false, defaultValue = "" + ClauseSearchService.DEFAULT_PAGE_SIZE) int pageSize,
    @RequestParam(name = "minResults", required = false, defaultValue = "" + ClauseSearchService.DEFAULT_MIN_RESULTS) int minResults
  ) throws OpenSearchException {
    try (MetricsTimer t = MetricsHelper.recordTime("API.Clause.Search.GET")) {
      log.debug("clauseSearch {}", term);
      return clauseSearchService.search(term, baseType, kinds, pageNumber, pageSize, minResults);
    }
  }
}
