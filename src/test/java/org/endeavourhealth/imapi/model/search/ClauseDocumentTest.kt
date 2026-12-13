package org.endeavourhealth.imapi.model.search

import com.fasterxml.jackson.databind.ObjectMapper
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import org.endeavourhealth.imapi.model.tripletree.TTIriRef.iri
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ClauseDocumentTest {
  private val im = "http://endhealth.info/im#"

  private fun systolicSet() = ClauseDocument()
    .setKind(ClauseKind.SET)
    .setType(TTIriRef.iri("${im}Observation", "Observation"))
    .addPath("${im}concept ${im}Observation ${im}patient ${im}Patient")
    .setId("${im}VSET_SystolicBP")
    .setLabel("Systolic blood pressure")
    .addTerm("Systolic blood pressure")
    .addTerm("Systolic BP")

  @Test
  fun idIsDeterministicSha1() {
    val a = systolicSet()
    val b = systolicSet()
    assertEquals(a.id, b.id)
    assertEquals(40, a.id!!.length)
  }


  @Test
  fun addTermBuildsKeyTermsAndShortestLength() {
    val doc = systolicSet()
    assertEquals(linkedSetOf("Systolic blood pressure", "Systolic BP"), doc.terms)
    assertEquals(linkedSetOf("systolicbloodpressure", "systolicbp"), doc.keyTerms)
    assertEquals("Systolic BP".length, doc.termLength)
  }

  @Test
  fun keyTermIsTruncatedTo30() {
    val key = ClauseDocument.normaliseKeyTerm("A very (long) term-name, that/exceeds the_limit.")
    assertEquals(30, key.length)
    assertEquals("averylongtermnamethatexceedsth", key)
  }

  @Test
  fun nonPositiveWeightIsDropped() {
    assertNull(ClauseDocument().setWeight(0).weight)
    assertNull(ClauseDocument().setWeight(-1).weight)
    assertEquals(5, ClauseDocument().setWeight(5).weight)
  }

  @Test
  fun serialisesToIndexShapeAndRoundTrips() {
    val mapper = ObjectMapper()
    val set= iri("${im}VSET_SystolicBP")
    val doc = ClauseDocument()
      .setKind(ClauseKind.CONCEPT)
      .setType(TTIriRef.iri("${im}Observation", "Observation"))
      .addPath("${im}concept ${im}Observation ${im}patient ${im}Patient")
      .setId("http://snomed.info/sct#271649006")
      .setLabel("Systolic arterial pressure")
      .addTerm("Systolic arterial pressure")
      .addMemberOf(set)
      .setWeight(1200)


    val json = mapper.readTree(mapper.writeValueAsString(doc))
    assertEquals("CONCEPT", json["kind"].asText())
    assertEquals("${im}Observation", json["type"]["iri"].asText())
    assertEquals("Observation", json["type"]["name"].asText())
    assertEquals("active", json["status"].asText())
    assertEquals("${im}VSET_SystolicBP", json["memberOf"][0]["iri"].asText())

    val back = mapper.readValue(mapper.writeValueAsString(doc), ClauseDocument::class.java)
    assertEquals(doc.id, back.id)
    assertEquals(doc.kind, back.kind)
    assertEquals(doc.terms, back.terms)
    assertEquals(doc.keyTerms, back.keyTerms)
    assertEquals(doc.termLength, back.termLength)
    assertEquals(doc.memberOf, back.memberOf)
    assertEquals(doc.weight, back.weight)
  }

  @Test
  fun propertyDocOmitsValueAndMemberOf() {
    val mapper = ObjectMapper()
    val doc = ClauseDocument()
      .setKind(ClauseKind.PROPERTY)
      .setType(TTIriRef.iri("${im}Patient", "Patient"))
      .setLabel("age")
      .addTerm("age")
      .addTerm("Patient")
    val json = mapper.readTree(mapper.writeValueAsString(doc))
    assertFalse(json.has("value"))
    assertFalse(json.has("memberOf"))
    assertFalse(json.has("weight"))
  }
}
