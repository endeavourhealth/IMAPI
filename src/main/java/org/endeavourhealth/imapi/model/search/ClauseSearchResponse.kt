package org.endeavourhealth.imapi.model.search

/** Clause search results grouped as Properties, Sets, Concepts. */
class ClauseSearchResponse {
  var term: String? = null

  /** The spelling-corrected text when the search was re-run with it, otherwise null. */
  var corrected: String? = null
  var groups: MutableList<ClauseGroup> = mutableListOf()
}
