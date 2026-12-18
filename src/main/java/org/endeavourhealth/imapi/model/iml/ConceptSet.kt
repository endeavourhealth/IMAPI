package org.endeavourhealth.imapi.model.iml

import org.endeavourhealth.imapi.model.imq.Query
import org.endeavourhealth.imapi.model.tripletree.TTIriRef

class ConceptSet : Entity() {
  var definition: Query? = null
    private set
  var hasMember: MutableSet<TTIriRef>? = null
    private set
  var usedIn: MutableSet<TTIriRef>? = null
    private set
  var avoidReplacedBy: Boolean? = null
    private set

  fun setAvoidReplacedBy(avoidReplacedBy: Boolean?): ConceptSet {
    this.avoidReplacedBy = avoidReplacedBy
    return this;
  }

  fun setUsedIn(usedIn: MutableSet<TTIriRef>?): ConceptSet {
    this.usedIn = usedIn
    return this
  }

  fun addUsedIn(query: TTIriRef): ConceptSet {
    if (this.usedIn == null) this.usedIn = hashSetOf()
    this.usedIn?.add(query)
    return this
  }

  fun setDefinition(definition: Query?): ConceptSet {
    this.definition = definition
    return this
  }

  fun setHasMember(hasMember: MutableSet<TTIriRef>?): ConceptSet {
    this.hasMember = hasMember
    return this
  }

  fun addHasMember(member: TTIriRef): ConceptSet {
    if (this.hasMember == null) this.hasMember = hashSetOf()
    this.hasMember?.add(member)
    return this
  }
}
