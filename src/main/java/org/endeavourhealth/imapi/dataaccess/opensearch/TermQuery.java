package org.endeavourhealth.imapi.dataaccess.opensearch;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;

public class TermQuery extends OsQuery {
  private final String field;
  private final String value;
  private Float boost;

  public TermQuery(String field, String value) {
    this.field = field;
    this.value = value;
  }

  public TermQuery boost(float boost) {
    this.boost = boost;
    return this;
  }

  @Override
  public ObjectNode toJson() {
    ObjectNode node = SharedObjectMapper.INSTANCE.createObjectNode();
    ObjectNode body = node.putObject("term").putObject(field);
    body.put("value", value);
    if (boost != null) body.put("boost", boost);
    return node;
  }
}
