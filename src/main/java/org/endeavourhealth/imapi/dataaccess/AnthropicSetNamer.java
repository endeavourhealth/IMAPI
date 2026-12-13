package org.endeavourhealth.imapi.dataaccess;


import com.anthropic.core.JsonValue;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.endeavourhealth.imapi.model.set.SetName;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;

public class AnthropicSetNamer {
  private static final String DEFAULT_MODEL = "claude-opus-5-5";
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String SYSTEM_PROMPT = """
    You are a clinical terminology specialist who curates value sets / concept sets \
    for health records analytics (SNOMED CT, ICD-10, Read codes, dm+d and similar).
    
    You will be given the member concepts of one concept set. Give the set a name that \
    a clinician or analyst would immediately recognise as describing what the set is for.
    
    Naming rules:
    - 2 to 6 words, Title Case, no trailing punctuation.
    - Describe the unifying clinical theme (condition, procedure, drug class, finding, \
    observable, administrative category), not individual members.
    - Prefer standard clinical vocabulary (e.g. "Type 2 Diabetes Mellitus", \
    "Statin Medications", "Lower Limb Amputation") over lay terms.
    - Be as specific as the content allows: if every member is a beta-blocker, say so \
    rather than "Cardiovascular Drugs".
    - If the set mixes themes, name the dominant theme and mention the rest in the description.
    - Do not include the words "Set", "Codes", "Concepts" or "List".
    - The name must differ from every name already assigned to other sets, which are listed \
    for you; if the content is genuinely similar to one of them, add a distinguishing qualifier.
    
    The description is one or two sentences explaining the scope of the set and anything \
    notable (e.g. "Includes history-of and resolved codes", "Mixed: mostly X with some Y").
    """;


  public static SetName generateSetName(String setId,  String prompt) throws Exception {
    AnthropicClient client = AnthropicOkHttpClient.fromEnv();
    StructuredMessageCreateParams<SetName> params = MessageCreateParams.builder()
      .model(DEFAULT_MODEL)
      .maxTokens(16000L)
      .system(SYSTEM_PROMPT)
      // Structured output: JSON schema derived from the SetName record, parsed for us.
      // Effort: naming is a light task; MEDIUM is a good balance. Raise to HIGH if names look weak.
      .outputConfig(StructuredOutputConfig.<SetName>builder()
        .format(SetName.class)
        .effort(OutputConfig.Effort.MEDIUM)
        .build())
      .addUserMessage(prompt.toString())
      // If a safety classifier declines the request, let the server retry on a fallback model.
      .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
      .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
      .build();

    StructuredMessage<SetName> response = client.messages().create(params);

    Optional<StopReason> stop = response.stopReason();
    if (stop.isPresent() && stop.get().equals(StopReason.REFUSAL)) {
      System.err.println("  Request for " + setId + " was declined by the model.");
      return null;
    }
    if (stop.isPresent() && stop.get().equals(StopReason.MAX_TOKENS)) {
      System.err.println("  Response for " + setId + " was cut off (max_tokens).");
      return null;
    }
    Optional<SetName> result=response.content().stream()
      .flatMap(block -> block.text().stream())
      .map(StructuredTextBlock::text)
      .findFirst();
    return result.orElse(null);
  }
}
