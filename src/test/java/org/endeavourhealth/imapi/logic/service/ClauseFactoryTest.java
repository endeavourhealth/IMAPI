package org.endeavourhealth.imapi.logic.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.endeavourhealth.imapi.model.imq.Entail;
import org.endeavourhealth.imapi.model.imq.Query;
import org.endeavourhealth.imapi.model.search.ClauseDocument;
import org.endeavourhealth.imapi.model.search.ClauseKind;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClauseFactoryTest {
  private static final String IM = "http://endhealth.info/im#";
  private static final String PATIENT = IM + "Patient";

  @Test
  void propertyOnBaseType() throws Exception {
    ClauseDocument age = new ClauseDocument().setId(IM + "age").setKind(ClauseKind.PROPERTY).setLabel("age");
    Query clause = ClauseFactory.toClause(age, PATIENT, IM + "age");
    assertThat(clause.getTypeOf().getIri()).isEqualTo(PATIENT);
    assertThat(clause.getTypeOf().getName()).isEqualTo("Patient");
    assertThat(clause.getWhere().getIri()).isEqualTo(IM + "age");
    assertThat(clause.getWhere().getName()).isEqualTo("age");
    assertThat(clause.getWhere().getIs()).isNull();
    assertThat(clause.getPath()).isNull();
    JsonNode json = SharedObjectMapper.INSTANCE.valueToTree(clause);
    assertThat(json.path("where").path("iri").asText()).isEqualTo(IM + "age");
  }

  @Test
  void setUsesMemberOfThroughPath() throws Exception {
    ClauseDocument set = new ClauseDocument().setId(IM + "VSET_SystolicBP").setKind(ClauseKind.SET).setLabel("Systolic blood pressure");
    Query clause = ClauseFactory.toClause(set, PATIENT, IM + "observation " + IM + "concept");
    assertThat(clause.getPath()).hasSize(1);
    assertThat(clause.getPath().getFirst().getIri()).isEqualTo(IM + "observation");
    assertThat(clause.getPath().getFirst().getAs()).isEqualTo("Observation");
    assertThat(clause.getWhere().getNodeRef()).isEqualTo("Observation");
    assertThat(clause.getWhere().getIri()).isEqualTo(IM + "concept");
    assertThat(clause.getWhere().getIs()).hasSize(1);
    assertThat(clause.getWhere().getIs().getFirst().getIri()).isEqualTo(IM + "VSET_SystolicBP");
    assertThat(clause.getWhere().getIs().getFirst().getName()).isEqualTo("Systolic blood pressure");
    assertThat(clause.getWhere().getIs().getFirst().getEntails()).isEqualTo(Entail.memberOf);
    JsonNode json = SharedObjectMapper.INSTANCE.valueToTree(clause);
    assertThat(json.toString()).contains("\"^\"");
  }

  @Test
  void conceptUsesDescendantsOrSelfOfThroughNestedPath() {
    ClauseDocument concept = new ClauseDocument().setId("http://snomed.info/sct#271649006").setKind(ClauseKind.CONCEPT).setLabel("Systolic arterial pressure");
    Query clause = ClauseFactory.toClause(concept, PATIENT, IM + "episode " + IM + "observation " + IM + "concept");
    assertThat(clause.getPath().getFirst().getIri()).isEqualTo(IM + "episode");
    assertThat(clause.getPath().getFirst().getAs()).isNull();
    assertThat(clause.getPath().getFirst().getPath().getFirst().getIri()).isEqualTo(IM + "observation");
    assertThat(clause.getPath().getFirst().getPath().getFirst().getAs()).isEqualTo("Observation");
    assertThat(clause.getWhere().getNodeRef()).isEqualTo("Observation");
    assertThat(clause.getWhere().getIs().getFirst().getEntails()).isEqualTo(Entail.descendantsOrSelfOf);
  }
}
