package org.endeavourhealth.imapi.model.search

import com.fasterxml.jackson.annotation.JsonInclude
import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.tripletree.TTIriRef

/**
 * One ranked clause candidate returned by the clause search (specs/ClauseIndexSpecification.md §7).
 * A clause index document with several property paths gives one suggestion per path.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
class ClauseSuggestion {
  /** Id of the clause index document (the entity IRI). */
  var id: String? = null
  var kind: ClauseKind? = null
  var label: String? = null

  /** The base type the clause starts from, e.g. Patient. */
  var type: TTIriRef? = null

  /** The space separated property path from the base type, ending in the property. */
  var path: String? = null
  var property: TTIriRef? = null

  /** The set or concept. Absent for PROPERTY. */
  var value: TTIriRef? = null

  /** Label of the concept hit whose set membership produced this SET suggestion. */
  var viaConcept: String? = null
  var score: Double? = null

  /** autocomplete, fuzzy or expansion. */
  var stage: String? = null
  var clause: Query? = null
}
