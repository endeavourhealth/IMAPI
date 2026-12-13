package org.endeavourhealth.imapi.dataaccess.opensearch;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;

/**
 * Boosts relevance by the value of a rank_feature field, using the saturation function.
 */
public class RankFeatureQuery extends OsQuery {
  private final String field;
  private Double saturationPivot;
  private Float boost;

  public RankFeatureQuery(String field) {
    this.field = field;
  }

  public RankFeatureQuery saturationPivot(double pivot) {
    this.saturationPivot = pivot;
    return this;
  }

  public RankFeatureQuery boost(float boost) {
    this.boost = boost;
    return this;
  }

  @Override
  public ObjectNode toJson() {
    ObjectNode node = SharedObjectMapper.INSTANCE.createObjectNode();
    ObjectNode body = node.putObject("rank_feature");
    body.put("field", field);
    if (saturationPivot != null) body.putObject("saturation").put("pivot", saturationPivot);
    if (boost != null) body.put("boost", boost);
    return node;
  }
}
