package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

@JsonPropertyOrder("iri", "name", "property")
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
class NodeShape : TTIriRef() {
  var subType: MutableList<TTIriRef>? = null
    private set
  var property: MutableList<PropertyShape>? = null
    private set
  var definingProperty: TTIriRef? = null
    private set
  var inverseProperty: TTIriRef? = null
    private set
  var folder: MutableList<NodeShape>? = null
    private set
  var type: MutableList<NodeShape>? = null
    private set

  fun setType(type: MutableList<NodeShape>?): NodeShape {
    this.type = type
    return this
  }

  fun addType(type: NodeShape): NodeShape {
    if (this.type == null) {
      this.type = mutableListOf()
    }
    this.type?.add(type)
    return this
  }

  fun type(builder: Consumer<NodeShape>): NodeShape {
    val type = NodeShape()
    addType(type)
    builder.accept(type)
    return this
  }

  fun setFolder(folder: MutableList<NodeShape>?): NodeShape {
    this.folder = folder
    return this
  }

  fun addFolder(folder: NodeShape): NodeShape {
    if (this.folder == null) {
      this.folder = mutableListOf()
    }
    this.folder?.add(folder)
    return this
  }

  fun folder(builder: Consumer<NodeShape>): NodeShape {
    val folder = NodeShape()
    addFolder(folder)
    builder.accept(folder)
    return this
  }

  fun setInverseProperty(inverseProperty: TTIriRef?): NodeShape {
    this.inverseProperty = inverseProperty
    return this
  }

  fun setDefiningProperty(definingProperty: TTIriRef?): NodeShape {
    this.definingProperty = definingProperty
    return this
  }

  fun setSubType(subType: MutableList<TTIriRef>?): NodeShape {
    this.subType = subType
    return this
  }

  fun addSubType(subType: TTIriRef): NodeShape {
    if (this.subType == null) {
      this.subType = mutableListOf()
    }
    this.subType?.add(subType)
    return this
  }

  fun subType(builder: Consumer<TTIriRef>): NodeShape {
    val subType = TTIriRef()
    addSubType(subType)
    builder.accept(subType)
    return this
  }

  fun setProperty(property: MutableList<PropertyShape>?): NodeShape {
    this.property = property
    return this
  }

  fun addProperty(property: PropertyShape): NodeShape {
    if (this.property == null) {
      this.property = mutableListOf()
    }
    this.property?.add(property)
    return this
  }

  fun property(builder: Consumer<PropertyShape>): NodeShape {
    val property = PropertyShape()
    addProperty(property)
    builder.accept(property)
    return this
  }
}
