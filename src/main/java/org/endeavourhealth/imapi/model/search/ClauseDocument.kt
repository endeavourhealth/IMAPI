package org.endeavourhealth.imapi.model.search

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonInclude
import org.endeavourhealth.imapi.model.imq.Path
import org.endeavourhealth.imapi.model.opensearch.Query
import org.endeavourhealth.imapi.model.tripletree.TTIriRef
import java.security.MessageDigest
import java.util.*
import kotlin.math.min

/**
 * One selectable query clause candidate in the clause index
 * (see specs/ClauseIndexSpecification.md §5.1).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
class ClauseDocument {
  var id: String? = null
    private set
  var kind: ClauseKind? = null
    private set

  /** Sort key for display order: PROPERTY=0, SET=1, CONCEPT=2 (ClauseKind declaration order). */
  val kindRank: Int?
    get() = kind?.ordinal
  var baseTypes: MutableSet<TTIriRef>? = null
    private set
  var paths:MutableSet<Path> = linkedSetOf()
    private set
  var label: String? = null
    private set
  var terms: MutableSet<String> = linkedSetOf()
    private set
  var keyTerms: MutableSet<String> = linkedSetOf()
    private set
  var memberOf: MutableSet<TTIriRef>? = null
    private set
  var usedSetCount: Int? =null
   private set
  var weight: Int? = null
    private set
  var status: String? = ACTIVE
    private set
  var termLength: Int? = null
    private set
  var memberCount: Int? = null
    private set

  fun setMemberCount(memberCount: Int?): ClauseDocument {
    this.memberCount = memberCount
    return this
  }

  fun setId(id: String?): ClauseDocument {
    this.id = id
    return this
  }

  fun setKind(kind: ClauseKind?): ClauseDocument {
    this.kind = kind
    return this
  }


  fun setUsedSetCount(usage: Int?): ClauseDocument {
    this.usedSetCount = usage
    return this
  }

  fun setPaths(paths:  MutableSet<Path>): ClauseDocument {
    this.paths = paths
    return this
  }


  fun setLabel(label: String?): ClauseDocument {
    this.label = label
    return this
  }

  fun setTerms(terms: MutableSet<String>): ClauseDocument {
    this.terms = linkedSetOf()
    this.keyTerms = linkedSetOf()
    this.termLength = null
    terms.forEach { addTerm(it) }
    return this
  }

  fun setKeyTerm(keyTerm: MutableSet<String>): ClauseDocument {
    this.keyTerms = keyTerm
    return this
  }

  fun setMemberOf(memberOf: MutableSet<TTIriRef>?): ClauseDocument {
    this.memberOf = memberOf
    return this
  }

  fun setWeight(weight: Int?): ClauseDocument {
    this.weight = if (weight != null && weight > 0) weight else null
    return this
  }

  fun setStatus(status: String?): ClauseDocument {
    this.status = status
    return this
  }

  fun setTermLength(termLength: Int?): ClauseDocument {
    this.termLength = termLength
    return this
  }

  /** Adds a synonym, its normalised key term, and updates the shortest term length. */
  fun addTerm(term: String?): ClauseDocument {
    if (term.isNullOrBlank()) return this
    terms.add(term)
    val key = normaliseKeyTerm(term)
    if (key.isNotEmpty()) keyTerms.add(key)
    if (termLength == null || term.length < termLength!!) termLength = term.length
    return this
  }
  fun addKeyTerm(term: String?): ClauseDocument {
    if (term.isNullOrBlank()) return this
    keyTerms.add(term)
    val key = normaliseKeyTerm(term)
    if (key.isNotEmpty()) keyTerms.add(key)
    return this
  }
  fun setBaseTypes(baseTypes: MutableSet<TTIriRef>): ClauseDocument {
    this.baseTypes = baseTypes
    return this
  }
  fun addBaseType(baseType: TTIriRef): ClauseDocument {
    if (baseTypes == null) baseTypes = linkedSetOf()
    baseTypes!!.add(baseType)
    return this
  }

  fun addPath(path: Path?): ClauseDocument {
    if (path==null) return this
    paths.add(path)
    return this
  }

  fun addMemberOf(member: TTIriRef): ClauseDocument {
    if (memberOf == null) memberOf = linkedSetOf()
    memberOf!!.add(member)
    return this
  }



  companion object {
    const val ACTIVE = "active"
    const val INACTIVE = "inactive"

    private val KEY_TERM_STRIP = "[ '()\\-_./,]".toRegex()
    private const val KEY_TERM_MAX = 30

    /** Same normalisation as EntityDocument.addTermCode: strip punctuation and spaces, lowercase, max 30 chars. */
    @JvmStatic
    fun normaliseKeyTerm(term: String): String {
      val key = term.replace(KEY_TERM_STRIP, "").lowercase(Locale.getDefault())
      return key.substring(0, min(key.length, KEY_TERM_MAX))
    }

  }
}
