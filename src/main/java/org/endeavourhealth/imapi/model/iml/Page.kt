package org.endeavourhealth.imapi.model.iml

class Page {
  var pageNumber: Int? = null
    private set
  var pageSize: Int? = null
    private set
  var offset: Int? = null
    private set

  fun setOffset(offset: Int?): Page {
    this.offset = offset
    return this
  }

  fun setPageNumber(pageNumber: Int?): Page {
    this.pageNumber = pageNumber
    return this
  }

  fun setPageSize(pageSize: Int?): Page {
    this.pageSize = pageSize
    return this
  }
}
