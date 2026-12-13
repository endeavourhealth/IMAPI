package org.endeavourhealth.imapi.logic.service;

import org.endeavourhealth.imapi.model.imq.*;
import org.endeavourhealth.imapi.model.search.ClauseDocument;
import org.endeavourhealth.imapi.model.search.ClauseKind;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a clause index document and one of its property paths into an IMQ clause (specs/ClauseIndexSpecification.md §6).
 * <p>
 * A path is the space separated list of property IRIs from the base type, as written by the InformationManager
 * UsedEntityCollector, e.g. "im#observation im#concept". All but the last become nested IMQ paths; the last is the
 * where property, referring to the innermost path by its variable.
 */
public class ClauseFactory {

  private ClauseFactory() {
  }

  public static Query toClause(ClauseDocument document, String baseType, String path) {
    List<String> steps = steps(path);
    if (steps.isEmpty()) throw new IllegalArgumentException("A clause needs a property path");
    String property = steps.getLast();
    Query query = new Query().setTypeOf(new Node().setIri(baseType).setName(localName(baseType)));
    Where where = new Where().setIri(property).setName(nameOfProperty(document, property));
    if (document.getKind() == ClauseKind.SET || document.getKind() == ClauseKind.CONCEPT) {
      Entail entail = document.getKind() == ClauseKind.SET ? Entail.memberOf : Entail.descendantsOrSelfOf;
      List<Node> is = new ArrayList<>();
      is.add(new Node().setIri(document.getId()).setName(document.getLabel()).setEntails(entail));
      where.setIs(is);
    }
    if (steps.size() > 1) {
      Path root = null;
      Path current = null;
      for (String step : steps.subList(0, steps.size() - 1)) {
        Path next = new Path().setIri(step).setName(localName(step));
        if (root == null) root = next;
        else current.setPath(new ArrayList<>(List.of(next)));
        current = next;
      }
      String variable = variableOf(current.getIri());
      current.setAs(variable);
      where.setNodeRef(variable);
      query.setPath(new ArrayList<>(List.of(root)));
    }
    return query.setWhere(where);
  }

  public static List<String> steps(String path) {
    if (path == null || path.isBlank()) return List.of();
    return List.of(path.trim().split("\\s+"));
  }

  public static String localName(String iri) {
    if (iri == null) return null;
    int hash = Math.max(iri.lastIndexOf('#'), iri.lastIndexOf('/'));
    return hash > -1 && hash < iri.length() - 1 ? iri.substring(hash + 1) : iri;
  }

  private static String nameOfProperty(ClauseDocument document, String property) {
    if (document.getKind() == ClauseKind.PROPERTY && property.equals(document.getId()) && document.getLabel() != null)
      return document.getLabel();
    return localName(property);
  }

  private static String variableOf(String iri) {
    String name = localName(iri);
    return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
  }
}
