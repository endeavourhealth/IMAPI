package org.endeavourhealth.imapi.model.iml

class IMLLanguage {
  var text: String? = null
    private set
  var lang: String? = null
    private set
  var info: MutableMap<String, String> = hashMapOf()
    private set
  var definitions: MutableMap<String, String> = hashMapOf()
    private set
  var prefixes: MutableMap<String, String> = hashMapOf()
    private set
  var keywords: MutableSet<String> = hashSetOf()
    private set
  var booleans: MutableSet<String> = hashSetOf()
    private set
  var alerts: MutableSet<String> = hashSetOf()
    private set
  var iriVariables: MutableMap<String, MutableSet<String>> = hashMapOf()
    private set

  init {
    this.keywords.addAll(
      mutableSetOf<String>(
        "define",
        "assign",
        "match",
        "as",
        "from",
        "where",
        "if",
        "prefix",
        "info",
        "default"
      )
    )
    this.booleans.addAll(mutableSetOf("either", "and", "or"))
    this.alerts.addAll(mutableSetOf("exclude", "warning"))
  }

  fun setIriVariables(iriVariables: MutableMap<String, MutableSet<String>>): IMLLanguage {
    this.iriVariables = iriVariables
    return this
  }

  fun setText(text: String?): IMLLanguage {
    this.text = text
    return this
  }

  fun setLang(lang: String?): IMLLanguage {
    this.lang = lang
    return this
  }

  fun setInfo(info: MutableMap<String, String>): IMLLanguage {
    this.info = info
    return this
  }

  fun setDefinitions(definitions: MutableMap<String, String>): IMLLanguage {
    this.definitions = definitions
    return this
  }

  fun setKeywords(keywords: MutableSet<String>): IMLLanguage {
    this.keywords = keywords
    return this
  }

  fun setPrefixes(prefixes: MutableMap<String, String>): IMLLanguage {
    this.prefixes = prefixes
    return this
  }
}
