package org.endeavourhealth.imapi.dataaccess;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import org.endeavourhealth.imapi.dataaccess.opensearch.SearchSource;
import org.endeavourhealth.imapi.model.customexceptions.OpenSearchException;
import org.endeavourhealth.imapi.model.search.ClauseDocument;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs searches against the clause index named by OPENSEARCH_CLAUSE_INDEX, built by the InformationManager
 * ClauseIndexSender. A missing index (or index name) gives empty results and a warning, never an error (NFR-3).
 */
public class ClauseRepository {
  public static final String INDEX_ENV = "OPENSEARCH_CLAUSE_INDEX";
  private static final Logger log = LoggerFactory.getLogger(ClauseRepository.class);
  private static final HttpClient HTTP = HttpClient.newHttpClient();

  /**
   * A document returned by a search, with its relevance score (null when not scored).
   */
  public record Hit(ClauseDocument document, Double score) {
  }

  public List<Hit> search(SearchSource source) throws OpenSearchException {
    JsonNode root = post(source.toString());
    List<Hit> hits = new ArrayList<>();
    if (root == null || !root.path("hits").has("hits")) return hits;
    for (JsonNode hit : root.get("hits").get("hits")) {
      try {
        ClauseDocument document = SharedObjectMapper.INSTANCE.treeToValue(hit.get("_source"), ClauseDocument.class);
        if (document.getId() == null) document.setId(hit.path("_id").asText(null));
        JsonNode score = hit.get("_score");
        hits.add(new Hit(document, score == null || score.isNull() ? null : score.asDouble()));
      } catch (JsonProcessingException e) {
        log.warn("Skipping unreadable clause document {}", hit.path("_id").asText());
      }
    }
    return hits;
  }

  /**
   * Runs the spelling suggester and replaces each word that has a suggestion.
   *
   * @return the corrected text, or null if nothing changed
   */
  public String correctSpelling(String text, ClauseQueryBuilder builder) throws OpenSearchException {
    JsonNode root = post(builder.spellingSuggestion(text).toString());
    if (root == null) return null;
    JsonNode suggestions = root.path("suggest").path("spell-check");
    if (!suggestions.isArray()) return null;
    List<String> words = new ArrayList<>(List.of(text.split(" ")));
    for (JsonNode suggestion : suggestions) {
      JsonNode options = suggestion.get("options");
      if (options == null || options.isEmpty()) continue;
      String original = suggestion.path("text").asText();
      String replacement = options.get(0).path("text").asText();
      if (original.equals(text)) return replacement.equals(text) ? null : replacement;
      int position = words.indexOf(original);
      if (position > -1) words.set(position, replacement);
    }
    String corrected = String.join(" ", words);
    return corrected.equals(text) ? null : corrected;
  }

  /**
   * Posts a _search body to the clause index.
   *
   * @return the response, or null if the index is not configured or does not exist
   */
  protected JsonNode post(String body) throws OpenSearchException {
    String url = System.getenv("OPENSEARCH_URL");
    String index = System.getenv(INDEX_ENV);
    if (url == null || index == null || index.isBlank()) {
      log.warn("OPENSEARCH_URL or {} is not set, clause search returns no results", INDEX_ENV);
      return null;
    }
    HttpResponse<String> response;
    try {
      HttpRequest request = HttpRequest.newBuilder()
        .uri(new URI(url + index + "/_search"))
        .header("Authorization", "Basic " + System.getenv("OPENSEARCH_AUTH"))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build();
      response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new OpenSearchException("Clause search interrupted", e);
    } catch (Exception e) {
      throw new OpenSearchException("Clause search failed", e);
    }
    if (response.statusCode() == 404) {
      log.warn("Clause index {} not found, clause search returns no results", index);
      return null;
    }
    if (response.statusCode() > 299) {
      log.debug("Clause search failed with code {}", response.statusCode());
      throw new OpenSearchException("Clause search failed. Error = " + response.body());
    }
    try {
      return SharedObjectMapper.INSTANCE.readTree(response.body());
    } catch (JsonProcessingException e) {
      throw new OpenSearchException("Could not parse OpenSearch response", e);
    }
  }
}
