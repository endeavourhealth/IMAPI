package org.endeavourhealth.imapi.dataaccess.opensearch;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;

import java.util.List;

/**
 * Matches text against several fields. Field names may carry a boost, e.g. "label^3".
 */
public class MultiMatchQuery extends OsQuery {
  private final String text;
  private final List<String> fields;
  private Fuzziness fuzziness;
  private Integer prefixLength;
  private Operator operator;

  public MultiMatchQuery(String text, List<String> fields) {
    this.text = text;
    this.fields = fields;
  }

  public MultiMatchQuery fuzziness(Fuzziness fuzziness) {
    this.fuzziness = fuzziness;
    return this;
  }

  public MultiMatchQuery prefixLength(int prefixLength) {
    this.prefixLength = prefixLength;
    return this;
  }

  public MultiMatchQuery operator(Operator operator) {
    this.operator = operator;
    return this;
  }

  @Override
  public ObjectNode toJson() {
    ObjectNode node = SharedObjectMapper.INSTANCE.createObjectNode();
    ObjectNode body = node.putObject("multi_match");
    body.put("query", text);
    ArrayNode array = body.putArray("fields");
    fields.forEach(array::add);
    if (fuzziness != null) body.put("fuzziness", fuzziness.value());
    if (prefixLength != null) body.put("prefix_length", prefixLength);
    if (operator != null) body.put("operator", operator.name());
    return node;
  }
}
