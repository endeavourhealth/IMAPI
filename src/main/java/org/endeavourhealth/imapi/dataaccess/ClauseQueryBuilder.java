package org.endeavourhealth.imapi.dataaccess;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.endeavourhealth.imapi.dataaccess.opensearch.*;
import org.endeavourhealth.imapi.model.search.ClauseDocument;
import org.endeavourhealth.imapi.model.search.ClauseKind;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;

import java.util.Collection;
import java.util.List;

/**
 * Builds the OpenSearch requests run against the clause index (specs/ClauseIndexSpecification.md §5.1).
 * The index is built by the InformationManager ClauseIndexSender.
 */
public class ClauseQueryBuilder {
  public static final int DEFAULT_SIZE = 30;
  public static final double DEFAULT_WEIGHT_PIVOT = 1000;
  static final String[] SOURCE_FIELDS = {
    "id", "kind", "label", "paths", "memberOf", "weight", "usedSetCount", "termLength", "status"
  };

  private final double weightPivot;
  private final int size;

  public ClauseQueryBuilder() {
    this(DEFAULT_WEIGHT_PIVOT, DEFAULT_SIZE);
  }

  public ClauseQueryBuilder(double weightPivot, int size) {
    this.weightPivot = weightPivot;
    this.size = size;
  }

  /**
   * Same normalisation as IMQToOS.buildQuery: strips quotes and braces, trims and collapses whitespace.
   *
   * @return the normalised text, or null if it is shorter than 2 characters
   */
  public static String normalise(String text) {
    if (text == null) return null;
    String normalised = text.replace("\"", "").replace("{", "").replace("}", "")
      .trim().replaceAll("\\s+", " ");
    return normalised.length() < 2 ? null : normalised;
  }

  /**
   * Stage 1: exact, key term prefix and edge n-gram matches on label and terms, boosted by weight.
   */
  public SearchSource autocomplete(String text, Collection<ClauseKind> kinds) {
    String keyTerm = ClauseDocument.normaliseKeyTerm(text);
    BoolQuery textMatch = new BoolQuery()
      .should(new TermQuery("label.keyword", text).boost(10))
      .should(new PrefixQuery("keyTerms", keyTerm).caseInsensitive(true).boost(6))
      .should(new MatchQuery("label.prefix", text).operator(Operator.AND).boost(4))
      .should(new MatchQuery("terms.prefix", text).operator(Operator.AND).boost(2))
      .minimumShouldMatch(1);
    BoolQuery query = filtered(kinds)
      .must(textMatch)
      .should(new MatchQuery("label.shingle", text).boost(1))
      .should(new RankFeatureQuery("weight").saturationPivot(weightPivot).boost(3));
    return sorted(new SearchSource().size(size).query(query));
  }

  /**
   * Stage 2: fuzzy match on label and terms, used when stage 1 finds too few.
   */
  public SearchSource fuzzy(String text, Collection<ClauseKind> kinds) {
    BoolQuery query = filtered(kinds)
      .must(new MultiMatchQuery(text, List.of("label^3", "terms"))
        .fuzziness(Fuzziness.AUTO)
        .prefixLength(1)
        .operator(Operator.AND))
      .should(new RankFeatureQuery("weight").saturationPivot(weightPivot));
    return sorted(new SearchSource().size(size).query(query));
  }

  /**
   * Fetches active documents by id (the entity IRI), e.g. the sets a concept is a member of.
   */
  public SearchSource byIds(Collection<String> ids) {
    BoolQuery query = new BoolQuery()
      .filter(new TermQuery("status", ClauseDocument.ACTIVE))
      .filter(new TermsQuery("_id", ids));
    return new SearchSource().size(ids.size()).query(query).fetchSource(SOURCE_FIELDS);
  }

  /**
   * A term suggester on the terms field, as OSQuery.spellingCorrection does for the entity index.
   */
  public ObjectNode spellingSuggestion(String text) {
    ObjectNode node = SharedObjectMapper.INSTANCE.createObjectNode();
    node.put("size", 0);
    ObjectNode spellCheck = node.putObject("suggest").putObject("spell-check");
    spellCheck.put("text", text);
    spellCheck.putObject("term").put("field", "terms").put("sort", "score");
    return node;
  }

  private static BoolQuery filtered(Collection<ClauseKind> kinds) {
    BoolQuery query = new BoolQuery().filter(new TermQuery("status", ClauseDocument.ACTIVE));
    if (kinds != null && !kinds.isEmpty() && kinds.size() < ClauseKind.values().length)
      query.filter(new TermsQuery("kind", kinds.stream().map(Enum::name).sorted().toList()));
    return query;
  }

  private static SearchSource sorted(SearchSource source) {
    return source
      .sort("kindRank", "asc")
      .sortByScore()
      .sort("termLength", "asc")
      .trackScores(true)
      .fetchSource(SOURCE_FIELDS);
  }
}
