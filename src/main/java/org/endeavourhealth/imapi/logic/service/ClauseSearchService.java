package org.endeavourhealth.imapi.logic.service;

import org.endeavourhealth.imapi.dataaccess.ClauseQueryBuilder;
import org.endeavourhealth.imapi.dataaccess.ClauseRepository;
import org.endeavourhealth.imapi.dataaccess.ClauseRepository.Hit;
import org.endeavourhealth.imapi.model.customexceptions.OpenSearchException;
import org.endeavourhealth.imapi.model.search.*;
import org.endeavourhealth.imapi.model.tripletree.TTIriRef;
import org.endeavourhealth.imapi.vocabulary.NAMESPACE;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * Clause search over the clause index (specs/ClauseIndexSpecification.md §5): autocomplete, fuzzy fallback,
 * spelling correction, concept to set expansion, grouping by kind and clause generation.
 */
public class ClauseSearchService {
  public static final String DEFAULT_BASE_TYPE = NAMESPACE.IM + "Patient";
  public static final int DEFAULT_MIN_RESULTS = 5;
  public static final int DEFAULT_PAGE_SIZE = 10;
  static final String AUTOCOMPLETE = "autocomplete";
  static final String FUZZY = "fuzzy";
  static final String EXPANSION = "expansion";
  private static final Logger log = LoggerFactory.getLogger(ClauseSearchService.class);

  private final ClauseRepository repository;
  private final ClauseQueryBuilder builder;

  public ClauseSearchService() {
    this(new ClauseRepository(), new ClauseQueryBuilder());
  }

  public ClauseSearchService(ClauseRepository repository, ClauseQueryBuilder builder) {
    this.repository = repository;
    this.builder = builder;
  }

  /**
   * @param term       the text typed, at least 2 characters after normalisation
   * @param baseType   the type the clause starts from; the index paths are from Patient, the default
   * @param kinds      the kinds to return, or null/empty for all
   * @param pageNumber page within each group, from 1
   * @param pageSize   items per group
   * @param minResults fewer autocomplete hits than this runs the fuzzy stage
   */
  public ClauseSearchResponse search(String term, String baseType, Collection<ClauseKind> kinds,
                                     int pageNumber, int pageSize, int minResults) throws OpenSearchException {
    ClauseSearchResponse response = new ClauseSearchResponse();
    response.setTerm(term);
    String text = ClauseQueryBuilder.normalise(term);
    if (text == null) return response;
    String type = baseType == null || baseType.isBlank() ? DEFAULT_BASE_TYPE : baseType;
    Set<ClauseKind> wanted = kinds == null || kinds.isEmpty() ? EnumSet.allOf(ClauseKind.class) : EnumSet.copyOf(kinds);

    List<Staged> found = new ArrayList<>();
    repository.search(builder.autocomplete(text, wanted)).forEach(h -> found.add(new Staged(h, AUTOCOMPLETE, null)));
    if (found.size() < minResults) {
      repository.search(builder.fuzzy(text, wanted)).forEach(h -> found.add(new Staged(h, FUZZY, null)));
    }
    if (found.isEmpty()) {
      String corrected = repository.correctSpelling(text, builder);
      if (corrected != null) {
        response.setCorrected(corrected);
        repository.search(builder.autocomplete(corrected, wanted)).forEach(h -> found.add(new Staged(h, AUTOCOMPLETE, null)));
      }
    }

    List<Staged> merged = dedupeAndOrder(found);
    merged.addAll(expandConcepts(merged));
    response.setGroups(group(merged, type, wanted, Math.max(pageNumber, 1), Math.max(pageSize, 1)));
    return response;
  }

  /**
   * A hit with the stage that found it and, for expanded sets, the concept that led to it.
   */
  record Staged(Hit hit, String stage, String viaConcept) {
    ClauseDocument document() {
      return hit.document();
    }
  }

  /**
   * Removes repeated ids, keeping the first, then orders by kind. The sort is stable, so autocomplete hits stay
   * ahead of fuzzy hits within each kind.
   */
  static List<Staged> dedupeAndOrder(List<Staged> hits) {
    Map<String, Staged> byId = new LinkedHashMap<>();
    for (Staged staged : hits) {
      ClauseDocument document = staged.document();
      if (document.getId() == null || document.getKind() == null) continue;
      byId.putIfAbsent(document.getId(), staged);
    }
    List<Staged> ordered = new ArrayList<>(byId.values());
    ordered.sort(Comparator.comparingInt(s -> s.document().getKind().ordinal()));
    return ordered;
  }

  /**
   * FR-4: fetches the sets that concept hits are members of and are not already found, flagged with the concept.
   * Concepts in the index often have no path of their own (they come from set membership), so they also take the
   * paths of their sets.
   */
  private List<Staged> expandConcepts(List<Staged> merged) throws OpenSearchException {
    Map<String, ClauseDocument> found = new HashMap<>();
    merged.forEach(s -> found.put(s.document().getId(), s.document()));
    Map<String, String> viaConcept = new LinkedHashMap<>();
    for (Staged staged : merged) {
      ClauseDocument document = staged.document();
      if (document.getKind() != ClauseKind.CONCEPT || document.getMemberOf() == null) continue;
      for (TTIriRef set : document.getMemberOf()) {
        if (set.getIri() != null && !found.containsKey(set.getIri()))
          viaConcept.putIfAbsent(set.getIri(), document.getLabel());
      }
    }
    List<Staged> expanded = new ArrayList<>();
    if (!viaConcept.isEmpty()) {
      for (Hit hit : repository.search(builder.byIds(viaConcept.keySet()))) {
        ClauseDocument set = hit.document();
        if (set.getKind() != ClauseKind.SET || found.containsKey(set.getId())) continue;
        found.put(set.getId(), set);
        expanded.add(new Staged(new Hit(set, null), EXPANSION, viaConcept.get(set.getId())));
      }
    }
    for (Staged staged : merged) {
      ClauseDocument concept = staged.document();
      if (concept.getKind() != ClauseKind.CONCEPT || !concept.getPaths().isEmpty() || concept.getMemberOf() == null)
        continue;
      for (TTIriRef set : concept.getMemberOf()) {
        ClauseDocument setDocument = found.get(set.getIri());
        if (setDocument != null) setDocument.getPaths().forEach(concept::addPath);
      }
    }
    return expanded;
  }

  /**
   * Groups by kind in declaration order, one suggestion per document path, paged within each group.
   */
  private static List<ClauseGroup> group(List<Staged> hits, String baseType, Set<ClauseKind> wanted,
                                         int pageNumber, int pageSize) {
    Map<ClauseKind, ClauseGroup> groups = new EnumMap<>(ClauseKind.class);
    Map<ClauseKind, Integer> skipped = new EnumMap<>(ClauseKind.class);
    int skip = (pageNumber - 1) * pageSize;
    TTIriRef type = TTIriRef.iri(baseType, ClauseFactory.localName(baseType));
    for (Staged staged : hits) {
      ClauseDocument document = staged.document();
      ClauseKind kind = document.getKind();
      if (!wanted.contains(kind)) continue;
      if (document.getPaths().isEmpty()) {
        log.debug("Clause document {} has no path, skipped", document.getId());
        continue;
      }
      ClauseGroup group = groups.computeIfAbsent(kind, k -> {
        ClauseGroup g = new ClauseGroup();
        g.setKind(k);
        return g;
      });
      for (String path : document.getPaths()) {
        if (group.getItems().size() >= pageSize) break;
        if (skipped.merge(kind, 1, Integer::sum) <= skip) continue;
        group.getItems().add(suggestion(staged, type, path));
      }
    }
    List<ClauseGroup> result = new ArrayList<>();
    groups.values().stream().filter(g -> !g.getItems().isEmpty()).forEach(result::add);
    return result;
  }

  private static ClauseSuggestion suggestion(Staged staged, TTIriRef type, String path) {
    ClauseDocument document = staged.document();
    List<String> steps = ClauseFactory.steps(path);
    String property = steps.getLast();
    ClauseSuggestion suggestion = new ClauseSuggestion();
    suggestion.setId(document.getId());
    suggestion.setKind(document.getKind());
    suggestion.setLabel(document.getLabel());
    suggestion.setType(type);
    suggestion.setPath(path);
    suggestion.setProperty(TTIriRef.iri(property, document.getKind() == ClauseKind.PROPERTY && document.getLabel() != null
      ? document.getLabel() : ClauseFactory.localName(property)));
    if (document.getKind() != ClauseKind.PROPERTY)
      suggestion.setValue(TTIriRef.iri(document.getId(), document.getLabel()));
    suggestion.setViaConcept(staged.viaConcept());
    suggestion.setScore(staged.hit().score());
    suggestion.setStage(staged.stage());
    suggestion.setClause(ClauseFactory.toClause(document, type.getIri(), path));
    return suggestion;
  }
}
