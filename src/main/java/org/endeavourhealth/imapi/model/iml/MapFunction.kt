package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import com.fasterxml.jackson.annotation.JsonSetter
import org.endeavourhealth.imapi.model.imq.Argument
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

@JsonPropertyOrder("iri", "name", "argument")
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
class MapFunction : TTIriRef() {
  var argument: MutableList<Argument>? = null
    private set
  var conceptMap: MutableMap<String, String>? = null
    private set
  var defaultValue: TTIriRef? = null
    private set

  @JsonSetter
  fun setDefaultValue(defaultValue: TTIriRef?): MapFunction {
    this.defaultValue = defaultValue
    return this
  }

  override fun setIri(iri: String?): MapFunction {
    super.setIri(iri)
    return this
  }

  fun setConceptMap(conceptMap: MutableMap<String, String>?): MapFunction {
    this.conceptMap = conceptMap
    return this
  }

  fun addToConceptMap(from: String, to: String): MapFunction {
    if (this.conceptMap == null) this.conceptMap = hashMapOf()
    this.conceptMap?.put(from, to)
    return this
  }

  override fun setName(name: String?): MapFunction {
    super.setName(name)
    return this
  }

  fun setArgument(argument: MutableList<Argument>?): MapFunction {
    this.argument = argument
    return this
  }

  fun addArgument(argument: Argument): MapFunction {
    if (this.argument == null) this.argument = mutableListOf()
    this.argument?.add(argument)
    return this
  }

  fun argument(builder: Consumer<Argument>): MapFunction {
    val argument = Argument()
    addArgument(argument)
    builder.accept(argument)
    return this
  }

  fun addArgument(): Argument {
    if (this.argument == null) this.argument = mutableListOf()
    val newArg = Argument()
    this.argument?.add(newArg)
    return newArg
  }

  @JsonSetter
  fun setIri(iri: TTIriRef): MapFunction {
    super.setIri(iri.iri)
    return this
  }
}
