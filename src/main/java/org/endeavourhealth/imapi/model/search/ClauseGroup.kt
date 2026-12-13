package org.endeavourhealth.imapi.model.search

/** The suggestions of one kind, in rank order. */
class ClauseGroup {
  var kind: ClauseKind? = null
  var items: MutableList<ClauseSuggestion> = mutableListOf()
}
