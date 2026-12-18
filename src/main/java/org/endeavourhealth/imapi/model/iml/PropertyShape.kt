package org.endeavourhealth.imapi.model.iml

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import com.fasterxml.jackson.annotation.JsonSetter
import org.endeavourhealth.imapi.model.imq.Argument
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.util.function.Consumer

@JsonPropertyOrder(
  "iri",
  "label",
  "comment",
  "name",
  "order",
  "minCount",
  "maxCount",
  "componentType",
  "path",
  "datatype",
  "class",
  "node",
  "functionClause",
  "validation",
  "search",
  "select",
  "argument",
  "valueVariable",
  "isIri",
  "isTextValue",
  "isNumericValue",
  "forceIsValue",
  "builderChild",
  "showTitle"
)
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
class PropertyShape {
  var group: TTIriRef? = null
    private set
  var label: String? = null
    private set
  var comment: String? = null
    private set
  var name: String? = null
    private set
  var showTitle: Boolean? = null
    private set

  @get:JsonProperty(required = true)
  var order: Int = 0
    private set
  var minCount: Int? = null
    private set
  var maxCount: Int? = null
    private set
  var property: MutableList<PropertyShape>? = null
    private set

  @get:JsonProperty(required = true)
  var path: TTIriRef? = null
    private set
  var datatype: PropertyRange? = null
    private set
  var clazz: PropertyRange? = null
    private set
  var node: PropertyRange? = null
    private set
  var isIri: TTIriRef? = null
    private set
  var isNumericValue: String? = null
    private set
  var isTextValue: String? = null
    private set

  @get:JsonProperty(required = true)
  var componentType: TTIriRef? = null
    private set
  var validation: TTIriRef? = null
    private set
  var validationErrorMessage: String? = null
    private set
  var search: TTIriRef? = null
    private set
  var function: TTIriRef? = null
    private set
  var argument: MutableList<Argument>? = null
    private set
  var parameter: MutableList<ParameterShape>? = null
    private set
  var valueVariable: String? = null
    private set
  var valueIri: TTIriRef? = null
    private set
  var select: MutableList<TTIriRef>? = null
    private set
  var builderChild: Boolean? = null
    private set
  var expression: NodeShape? = null
    private set
  var forceIsValue: Boolean? = null
    private set
  var arrayButtons: ArrayButtons? = null
    private set
  var hasValue: Any? = null
    private set
  var hasValueType: TTIriRef? = null
    private set
  var definition: String? = null
    private set
  var ascending: String? = null
    private set
  var descending: String? = null
    private set
  var orderable = false
    private set
  var hasValueSet: TTIriRef? = null
  var definingProperty = false
  var isValidEntity: TTIriRef? = null
  var highCardinality: Boolean? = null
  var isValidArguments: MutableList<Argument>? = null
    private set
  var inversePath: TTIriRef? = null
    private set
  var isAssociation: Boolean = false
    private set

  fun setAssociation(association: Boolean): PropertyShape {
    this.isAssociation = association
    return this
  }

  fun setInversePath(inversePath: TTIriRef?): PropertyShape {
    this.inversePath = inversePath
    return this
  }

  fun setAscending(ascending: String?): PropertyShape {
    this.ascending = ascending
    return this
  }

  fun setDescending(descending: String?): PropertyShape {
    this.descending = descending
    return this
  }

  fun setOrderable(orderable: Boolean): PropertyShape {
    this.orderable = orderable
    return this
  }

  fun setParameter(parameter: MutableList<ParameterShape>?): PropertyShape {
    this.parameter = parameter
    return this
  }

  fun addParameter(parameter: ParameterShape): PropertyShape {
    if (this.parameter == null) {
      this.parameter = mutableListOf()
    }
    this.parameter?.add(parameter)
    return this
  }

  fun parameter(builder: Consumer<ParameterShape>): PropertyShape {
    val parameter = ParameterShape()
    addParameter(parameter)
    builder.accept(parameter)
    return this
  }

  fun setGroup(group: TTIriRef?): PropertyShape {
    this.group = group
    return this
  }

  fun setHasValue(hasValue: Any?): PropertyShape {
    this.hasValue = hasValue
    return this
  }

  fun setHasValueType(hasValueType: TTIriRef?): PropertyShape {
    this.hasValueType = hasValueType
    return this
  }

  fun setDefinition(definition: String?): PropertyShape {
    this.definition = definition
    return this
  }

  fun setArrayButtons(arrayButtons: ArrayButtons?): PropertyShape {
    this.arrayButtons = arrayButtons
    return this
  }

  fun setForceIsValue(forceIsValue: Boolean?): PropertyShape {
    this.forceIsValue = forceIsValue
    return this
  }

  fun setValidationErrorMessage(validationErrorMessage: String?) {
    this.validationErrorMessage = validationErrorMessage
  }

  fun setBuilderChild(builderChild: Boolean?) {
    this.builderChild = builderChild
  }

  fun setExpression(expression: NodeShape?): PropertyShape {
    this.expression = expression
    return this
  }

  fun setSelect(select: MutableList<TTIriRef>?): PropertyShape {
    this.select = select
    return this
  }

  fun setValueVariable(valueVariable: String?): PropertyShape {
    this.valueVariable = valueVariable
    return this
  }

  @JsonSetter
  fun setArgument(argument: MutableList<Argument>?): PropertyShape {
    this.argument = argument
    return this
  }

  fun addArgument(arg: Argument): PropertyShape {
    if (this.argument == null) this.argument = mutableListOf()
    this.argument?.add(arg)
    return this
  }

  fun argument(builder: Consumer<Argument?>): PropertyShape {
    val arg = Argument()
    this.addArgument(arg)
    builder.accept(arg)
    return this
  }

  @JsonSetter
  fun setFunction(function: TTIriRef?): PropertyShape {
    this.function = function
    return this
  }

  fun setIsTextValue(isTextValue: String?): PropertyShape {
    this.isTextValue = isTextValue
    return this
  }

  fun setLabel(label: String?): PropertyShape {
    this.label = label
    return this
  }

  fun setComment(comment: String?): PropertyShape {
    this.comment = comment
    return this
  }

  fun setName(name: String?): PropertyShape {
    this.name = name
    return this
  }

  fun setShowTitle(showTitle: Boolean?): PropertyShape {
    this.showTitle = showTitle
    return this
  }

  fun setOrder(order: Int): PropertyShape {
    this.order = order
    return this
  }

  fun setMinCount(minCount: Int?): PropertyShape {
    this.minCount = minCount
    return this
  }

  fun setMaxCount(maxCount: Int?): PropertyShape {
    this.maxCount = maxCount
    return this
  }

  @JsonSetter
  fun setPath(path: TTIriRef?): PropertyShape {
    this.path = path
    return this
  }

  @JsonSetter
  fun setDatatype(datatype: PropertyRange?): PropertyShape {
    this.datatype = datatype
    return this
  }

  @JsonSetter
  fun setClazz(clazz: PropertyRange?): PropertyShape {
    this.clazz = clazz
    return this
  }

  fun setNode(node: PropertyRange?): PropertyShape {
    this.node = node
    return this
  }

  @JsonSetter
  fun setIsIri(isIri: TTIriRef?): PropertyShape {
    this.isIri = isIri
    return this
  }

  fun setIsNumericValue(isNumericValue: String?): PropertyShape {
    this.isNumericValue = isNumericValue
    return this
  }

  @JsonSetter
  fun setComponentType(componentType: TTIriRef?): PropertyShape {
    this.componentType = componentType
    return this
  }

  @JsonSetter
  fun setValidation(validation: TTIriRef?): PropertyShape {
    this.validation = validation
    return this
  }

  @JsonSetter
  fun setSearch(search: TTIriRef?): PropertyShape {
    this.search = search
    return this
  }

  fun setProperty(property: MutableList<PropertyShape>?): PropertyShape {
    this.property = property
    return this
  }

  fun addProperty(prop: PropertyShape): PropertyShape {
    if (null == this.property) this.property = mutableListOf()
    this.property?.add(prop)
    return this
  }

  @JsonSetter
  fun setValueIri(valueIri: TTIriRef?): PropertyShape {
    this.valueIri = valueIri
    return this
  }
}
