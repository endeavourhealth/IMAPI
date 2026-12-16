package org.endeavourhealth.imapi.controllers

import com.fasterxml.jackson.databind.JsonNode
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.endeavourhealth.imapi.logic.service.FunctionService
import org.endeavourhealth.imapi.model.requests.FunctionRequest
import org.endeavourhealth.imapi.utility.MetricsHelper
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.*
import org.springframework.web.context.annotation.RequestScope

@RestController
@RequestMapping("api/function/protected")
@CrossOrigin(origins = ["*"])
@Tag(name = "FunctionController")
@RequestScope
class FunctionController {
  private val log = LoggerFactory.getLogger(javaClass)

  @PostMapping("/callFunction")
  @Operation(
    summary = "function",
    description = "Runs a function IM passing in the iri of the function and a list (map) parameter name/ value arguments"
  )
  @Throws(Exception::class)
  fun callFunction(@RequestBody function: FunctionRequest): JsonNode? {
    MetricsHelper.recordTime("API.Function.CallFunction.POST").use { t ->
      log.debug("callFunction")
      val iri = requireNotNull(function.functionIri) { "function Iri is null" }
      return FunctionService().callFunction(iri, function.arguments)
    }
  }
}
