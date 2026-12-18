package org.endeavourhealth.imapi.model.iml

class Binding {
  var predicateBinding: MutableMap<String, String> = HashMap()
    private set
  var predicateObject: MutableMap<String, Binding> = HashMap()
    private set

  fun setPredicateBinding(predicateBinding: MutableMap<String, String>): Binding {
    this.predicateBinding = predicateBinding
    return this
  }

  fun setPredicateObject(predicateObject: MutableMap<String, Binding>): Binding {
    this.predicateObject = predicateObject
    return this
  }
}
