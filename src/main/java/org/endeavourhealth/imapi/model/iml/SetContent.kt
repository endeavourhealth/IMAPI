package org.endeavourhealth.imapi.model.iml

class SetContent {
  var name: String? = null
    private set
  var description: String? = null
    private set
  var status: String? = null
    private set
  var version: Int = 0
    private set
  var setDefinition: String? = null
    private set
  var subsets: MutableSet<String>? = null
    private set
  var concepts: MutableSet<Concept>? = null
    private set

  fun setName(name: String?): SetContent {
    this.name = name
    return this
  }

  fun setDescription(description: String?): SetContent {
    this.description = description
    return this
  }

  fun setStatus(status: String?): SetContent {
    this.status = status
    return this
  }

  fun setVersion(version: Int): SetContent {
    this.version = version
    return this
  }

  fun setSetDefinition(setDefinition: String?): SetContent {
    this.setDefinition = setDefinition
    return this
  }

  fun setSubsets(subsets: MutableSet<String>?): SetContent {
    this.subsets = subsets
    return this
  }

  fun setConcepts(concepts: MutableSet<Concept>?): SetContent {
    this.concepts = concepts
    return this
  }
}
