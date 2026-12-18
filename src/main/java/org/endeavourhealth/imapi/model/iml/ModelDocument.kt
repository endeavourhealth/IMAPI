package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonPropertyOrder
import org.endeavourhealth.imapi.model.imq.QueryEntity
import org.endeavourhealth.imapi.model.tripletree.TTContext
import org.endeavourhealth.imapi.transforms.TTManager

/**
 * A document containing various instance entities conforming to data model shapes of various kinds
 */
@JsonPropertyOrder("context", "query")
class ModelDocument {
  var context: TTContext?
    private set
  var folder: MutableList<Entity>? = null
    private set
  var conceptSet: MutableList<ConceptSet>? = null
    private set
  var function: MutableList<MapFunction>? = null
    private set
  var query: MutableList<QueryEntity>? = null
    private set

  init {
    this.context = TTManager.getDefaultContext()
  }

  fun setContext(context: TTContext?): ModelDocument {
    this.context = context
    return this
  }

  fun setQuery(query: MutableList<QueryEntity>?): ModelDocument {
    this.query = query
    return this
  }

  fun addQuery(query: QueryEntity): ModelDocument {
    if (this.query == null) this.query = mutableListOf()
    this.query?.add(query)
    return this
  }

  fun setFolder(folder: MutableList<Entity>?): ModelDocument {
    this.folder = folder
    return this
  }

  fun addFolder(folder: Entity): ModelDocument {
    if (this.folder == null) this.folder = mutableListOf()
    this.folder?.add(folder)
    return this
  }

  fun setConceptSet(conceptSet: MutableList<ConceptSet>?): ModelDocument {
    this.conceptSet = conceptSet
    return this
  }

  fun addConceptSet(set: ConceptSet): ModelDocument {
    if (this.conceptSet == null) this.conceptSet = mutableListOf()
    this.conceptSet?.add(set)
    return this
  }

  fun setFunction(functionClause: MutableList<MapFunction>?): ModelDocument {
    this.function = functionClause
    return this
  }

  fun addFunction(functionClause: MapFunction): ModelDocument {
    if (this.function == null) this.function = mutableListOf()
    this.function!!.add(functionClause)
    return this
  }
}
