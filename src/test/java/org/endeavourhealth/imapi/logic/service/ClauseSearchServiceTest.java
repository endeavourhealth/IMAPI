package org.endeavourhealth.imapi.logic.service;

import org.endeavourhealth.imapi.dataaccess.ClauseQueryBuilder;
import org.endeavourhealth.imapi.dataaccess.ClauseRepository;
import org.endeavourhealth.imapi.dataaccess.ClauseRepository.Hit;
import org.endeavourhealth.imapi.dataaccess.opensearch.SearchSource;
import org.endeavourhealth.imapi.model.search.*;
import org.endeavourhealth.imapi.model.tripletree.TTIriRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ClauseSearchServiceTest {
  private static final String IM = "http://endhealth.info/im#";
  private static final String OBS_CONCEPT = IM + "observation " + IM + "concept";

  private ClauseRepository repository;
  private ClauseQueryBuilder builder;
  private ClauseSearchService service;
  private final SearchSource autocomplete = new SearchSource();
  private final SearchSource fuzzy = new SearchSource();
  private final SearchSource byIds = new SearchSource();

  @BeforeEach
  void setUp() {
    repository = mock(ClauseRepository.class);
    builder = mock(ClauseQueryBuilder.class);
    when(builder.autocomplete(any(), any())).thenReturn(autocomplete);
    when(builder.fuzzy(any(), any())).thenReturn(fuzzy);
    when(builder.byIds(any())).thenReturn(byIds);
    service = new ClauseSearchService(repository, builder);
  }

  private static ClauseDocument set(String local, String label) {
    return new ClauseDocument().setId(IM + local).setKind(ClauseKind.SET).setLabel(label).addPath(OBS_CONCEPT);
  }

  private static ClauseDocument concept(String iri, String label, String... sets) {
    ClauseDocument doc = new ClauseDocument().setId(iri).setKind(ClauseKind.CONCEPT).setLabel(label);
    for (String s : sets) doc.addMemberOf(TTIriRef.iri(IM + s));
    return doc;
  }

  private static Hit hit(ClauseDocument doc, double score) {
    return new Hit(doc, score);
  }

  @Test
  void shortTextReturnsEmptyWithoutSearching() throws Exception {
    ClauseSearchResponse response = service.search(" a ", null, null, 1, 10, 5);
    assertThat(response.getGroups()).isEmpty();
    verifyNoInteractions(repository);
  }

  @Test
  void conceptHitExpandsToItsSetsAndInheritsTheirPaths() throws Exception {
    ClauseDocument systolic = set("VSET_SystolicBP", "Systolic blood pressure");
    when(repository.search(autocomplete)).thenReturn(List.of(
      hit(concept("http://snomed.info/sct#271649006", "Systolic arterial pressure", "VSET_SystolicBP", "VSET_DiastolicBP"), 5),
      hit(systolic, 9), hit(set("x", "x"), 1), hit(set("y", "y"), 1), hit(set("z", "z"), 1)));
    when(repository.search(byIds)).thenReturn(List.of(hit(set("VSET_DiastolicBP", "Diastolic blood pressure"), 0)));

    ClauseSearchResponse response = service.search("blood press", null, null, 1, 10, 5);

    verify(builder, never()).fuzzy(any(), any());
    verify(builder).byIds(Set.of(IM + "VSET_DiastolicBP"));
    assertThat(response.getGroups()).extracting(ClauseGroup::getKind).containsExactly(ClauseKind.SET, ClauseKind.CONCEPT);
    List<ClauseSuggestion> sets = response.getGroups().getFirst().getItems();
    assertThat(sets).extracting(ClauseSuggestion::getLabel)
      .containsExactly("Systolic blood pressure", "x", "y", "z", "Diastolic blood pressure");
    ClauseSuggestion expanded = sets.getLast();
    assertThat(expanded.getViaConcept()).isEqualTo("Systolic arterial pressure");
    assertThat(expanded.getStage()).isEqualTo("expansion");
    ClauseSuggestion concept = response.getGroups().get(1).getItems().getFirst();
    assertThat(concept.getPath()).isEqualTo(OBS_CONCEPT);
    assertThat(concept.getProperty().getIri()).isEqualTo(IM + "concept");
    assertThat(concept.getType().getIri()).isEqualTo(IM + "Patient");
    assertThat(concept.getClause().getWhere().getIs().getFirst().getIri()).isEqualTo("http://snomed.info/sct#271649006");
  }

  @Test
  void fuzzyResultsAreAppendedWithoutDuplicatesAndGroupedByKind() throws Exception {
    ClauseDocument systolic = set("VSET_SystolicBP", "Systolic blood pressure");
    ClauseDocument age = new ClauseDocument().setId(IM + "age").setKind(ClauseKind.PROPERTY).setLabel("age").addPath(IM + "age");
    when(repository.search(autocomplete)).thenReturn(List.of(hit(systolic, 9)));
    when(repository.search(fuzzy)).thenReturn(List.of(hit(age, 2), hit(set("VSET_SystolicBP", "Systolic blood pressure"), 3)));

    ClauseSearchResponse response = service.search("blod presure", null, null, 1, 10, 5);

    assertThat(response.getGroups()).extracting(ClauseGroup::getKind).containsExactly(ClauseKind.PROPERTY, ClauseKind.SET);
    assertThat(response.getGroups().get(0).getItems().getFirst().getStage()).isEqualTo("fuzzy");
    assertThat(response.getGroups().get(1).getItems()).hasSize(1);
    assertThat(response.getGroups().get(1).getItems().getFirst().getStage()).isEqualTo("autocomplete");
    assertThat(response.getCorrected()).isNull();
  }

  @Test
  void noHitsRunsSpellingCorrection() throws Exception {
    SearchSource corrected = new SearchSource();
    when(builder.autocomplete(eq("blod presure"), any())).thenReturn(autocomplete);
    when(builder.autocomplete(eq("blood pressure"), any())).thenReturn(corrected);
    when(repository.search(autocomplete)).thenReturn(List.of());
    when(repository.search(fuzzy)).thenReturn(List.of());
    when(repository.correctSpelling("blod presure", builder)).thenReturn("blood pressure");
    when(repository.search(corrected)).thenReturn(List.of(hit(set("VSET_SystolicBP", "Systolic blood pressure"), 4)));

    ClauseSearchResponse response = service.search("blod presure", null, null, 1, 10, 5);

    assertThat(response.getCorrected()).isEqualTo("blood pressure");
    assertThat(response.getGroups()).hasSize(1);
  }

  @Test
  void kindFilterAndPagingApplyPerGroup() throws Exception {
    List<Hit> hits = new ArrayList<>();
    for (int i = 0; i < 5; i++) hits.add(hit(set("S" + i, "s" + i), 5 - i));
    hits.add(hit(new ClauseDocument().setId(IM + "age").setKind(ClauseKind.PROPERTY).setLabel("age").addPath(IM + "age"), 1));
    when(repository.search(autocomplete)).thenReturn(hits);

    ClauseSearchResponse response = service.search("ss", null, EnumSet.of(ClauseKind.SET), 2, 2, 1);

    assertThat(response.getGroups()).hasSize(1);
    assertThat(response.getGroups().getFirst().getItems()).extracting(ClauseSuggestion::getLabel).containsExactly("s2", "s3");
  }

  @Test
  void documentsWithoutPathsAreSkipped() throws Exception {
    when(repository.search(autocomplete)).thenReturn(List.of(
      hit(new ClauseDocument().setId(IM + "Observation").setKind(ClauseKind.SET).setLabel("Observation"), 3)));
    ClauseSearchResponse response = service.search("observation", null, null, 1, 10, 1);
    assertThat(response.getGroups()).isEmpty();
  }
}
