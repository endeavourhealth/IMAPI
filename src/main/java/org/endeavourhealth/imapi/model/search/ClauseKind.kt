package org.endeavourhealth.imapi.model.search

/**
 * The kind of query clause candidate held in the clause index.
 * Declaration order is the display group order (Properties, Sets, Concepts).
 */
enum class ClauseKind {
  /** Type + property, no value constraint. */
  PROPERTY,

  /** Type + property + concept set (memberOf entailment). */
  SET,

  /** Type + property + concept (descendantsOrSelfOf entailment). */
  CONCEPT,

  NODE_SHAPE
}
