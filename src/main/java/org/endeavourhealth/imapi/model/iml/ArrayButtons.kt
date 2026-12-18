package org.endeavourhealth.imapi.model.iml

class ArrayButtons {
  var up: Boolean = false
    private set
  var down: Boolean = false
    private set
  var plus: Boolean = false
    private set
  var minus: Boolean = false
    private set
  var addOnlyIfLast: Boolean = false
    private set

  fun setUp(up: Boolean): ArrayButtons {
    this.up = up
    return this
  }

  fun setDown(down: Boolean): ArrayButtons {
    this.down = down
    return this
  }

  fun setPlus(plus: Boolean): ArrayButtons {
    this.plus = plus
    return this
  }

  fun setMinus(minus: Boolean): ArrayButtons {
    this.minus = minus
    return this
  }

  fun setAddOnlyIfLast(addOnlyIfLast: Boolean): ArrayButtons {
    this.addOnlyIfLast = addOnlyIfLast
    return this
  }
}
