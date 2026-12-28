package org.endeavourhealth.imapi.dataaccess;

import org.endeavourhealth.imapi.queryengine.QueryValidator;
import org.endeavourhealth.imapi.vocabulary.IM;
import org.endeavourhealth.imapi.model.imq.*;
import org.endeavourhealth.imapi.model.requests.QueryRequest;
import org.endeavourhealth.imapi.model.tripletree.TTIriRef;

import java.util.*;
import java.util.stream.Collectors;

public class SparqlConverter {
  private final QueryRequest queryRequest;
  private final String tabs = "";
  int o = 0;
  String mainEntity;
  private Query query;
  private Update update;
  private Set<TTIriRef> statusFilter;
  private Set<TTIriRef> schemeFilter;
  private boolean activeOnly;

  public SparqlConverter(QueryRequest queryRequest) throws QueryException {
    this.queryRequest = queryRequest;
    if (queryRequest.getQuery() != null) {
      this.query = queryRequest.getQuery();
      new QueryValidator().validateQuery(this.query);
      if (query.isActiveOnly())
        this.activeOnly = true;
    } else
      this.update = queryRequest.getUpdate();
    if (queryRequest.getSchemeFilter()!=null)
      this.schemeFilter = queryRequest.getSchemeFilter();
  }

  public static String iriFromString(String iri) {
    if (iri.startsWith("http") || iri.startsWith("urn:"))
      return "<" + iri + ">";
    else return iri;
  }

  /**
   * Resolves a query $ variable value using the query request argument map
   *
   * @param value        the $alias is the query definition
   * @param queryRequest the Query request object submitted via the API
   * @return the value of the variable as a String
   * @throws QueryException if the variable is unresolvable
   */
  public String resolveReference(String value, QueryRequest queryRequest) throws QueryException {
    value = value.replace("$", "");
    if (null != queryRequest.getArgument()) {
      for (Argument argument : queryRequest.getArgument()) {
        String res = processArgument(queryRequest, argument, value);
        if (res != null) return res;
      }
    }
    return value;
  }

  private String processArgument(QueryRequest queryRequest, Argument argument, String value) throws QueryException {
    if (argument.getParameter().equals(value)) {
      if (null != argument.getValueData())
        return argument.getValueData();
      else if (null != argument.getValueIri()) {
        if (argument.getValueIri().getIri() != null)
          return "<" + argument.getValueIri().getIri() + ">";
        else throw new QueryException("Argument parameter " + value + " valueIri cannot be null or set requestAskIri");
      } else if (null != argument.getValueIriList()) {
        if (argument.getValueIriList().isEmpty())
          throw new QueryException("Argument parameter " + value + " valueIriList cannot be empty");
        return argument.getValueIriList().stream().map(iri -> "<" + iri.getIri() + ">").collect(Collectors.joining(" "));
      } else if (null != argument.getValueParameter()) {
        return argument.getValueParameter();
      } else if (null != argument.getValueDataList()) {
        if (argument.getValueDataList().isEmpty())
          throw new QueryException("Argument parameter " + value + " valueDataList cannot be empty");
        return String.join(",", argument.getValueDataList());
      } else if (null != argument.getValuePath()) {
        return argument.getValuePath().getIri();
      }
    }
    return null;
  }

  /**
   * Takes an IMQ select query model and converts to SPARQL
   *
   * @return String of SPARQL
   **/
  public String getSelectSparql(Set<TTIriRef> statusFilter, Set<TTIriRef> schemeFilter, boolean countOnly, boolean highestUsage) throws QueryException {
    this.statusFilter = statusFilter;
    this.schemeFilter = schemeFilter;
    return getFullSelectSparql(this.query, countOnly, highestUsage);
  }

  public String getSelectSparql(boolean countOnly, boolean highestUsage) throws QueryException {
    return getFullSelectSparql(this.query, countOnly, highestUsage);
  }


  public String getSelectSparql(Query query, Set<TTIriRef> statusFilter, Set<TTIriRef> schemeFilter, boolean countOnly, boolean highestUsage) throws QueryException {
    this.statusFilter = statusFilter;
    this.schemeFilter = schemeFilter;

    return getFullSelectSparql(query, countOnly, highestUsage);
  }

  private String getFullSelectSparql(Query query, boolean countOnly, boolean highestUsage) throws QueryException {
    StringBuilder fullSelectQl = new StringBuilder();
    fullSelectQl.append(getSelectSparql(query, countOnly));
    orderGroupLimit(fullSelectQl, query, countOnly, highestUsage);
    return fullSelectQl.toString();
  }


  private String getSelectSparql(Query query, boolean countOnly) throws QueryException {
    mainEntity = query.getAs() != null ? query.getAs() : "entity";
    StringBuilder selectQl = new StringBuilder();
    if (countOnly) {
      selectQl.append("SELECT");
      selectQl.append(" (count (distinct ?").append(mainEntity).append(") as ?count)");
    } else {
      selectQl.append("SELECT ");
      selectQl.append("distinct ");
      selectQl.append("?").append(mainEntity);
    }
    processQuery(query, selectQl, !countOnly);
    return selectQl.toString();

  }

  public String getAskSparql(Set<TTIriRef> statusFilter) throws QueryException {

    StringBuilder askQl = new StringBuilder();

    askQl.append("ASK ");
    processQuery(query, askQl, false);

    return askQl.toString();
  }

  private void processQuery(Query query, StringBuilder sparql, boolean includeReturns) throws QueryException {
    StringBuilder whereQl = new StringBuilder();
    mainEntity = "entity";
    if (query.getAs() != null)
      mainEntity = query.getAs();
    if (query.getParameter() != null)
      mainEntity = query.getParameter().replace("$", "");
    String mainSubject= mainEntity;
    if (this.queryRequest.isIncludeInactive())
      mainSubject= mainEntity+1;
    whereQl.append("WHERE {");
    if (query.getTypeOf() != null) {
      whereQl.append("?").append(mainSubject).append(" rdf:type ").append(iriFromString(query.getTypeOf().getIri())).append(".\n");
    }
    if (queryRequest.getAskIri() != null) {
      whereQl.append(" VALUES ").append("?").append(mainSubject).append("{").append(iriFromString(queryRequest.getAskIri())).append("}\n");
    }
    processMatch(sparql, whereQl, mainSubject, query);

    if ((includeReturns) && null != query.getReturn()) {
      for (Return returnProperty : query.getReturn()) {
        processReturn(sparql, whereQl, returnProperty, mainEntity);
      }

    }
    if (queryRequest.isIncludeInactive()){
      whereQl.append("\n{\n BIND (?").append(mainSubject).append(" as ?").append(mainEntity).append(")\n}\n");
      whereQl.append("UNION\n{\n");
      whereQl.append("?inactive <").append(IM.SUBSUMED_BY.toString()).append("> ?").append(mainSubject).append(".\n");
      whereQl.append(" Bind (?inactive as ?").append(mainEntity).append("\n)\n}\n");
    }


    sparql.append("\n");

    whereQl.append("}");

    sparql.append(whereQl).append("\n");
  }

  private void setStatusSchemes(StringBuilder whereQl,String subject) {
    o++;
    String statusVar = "status" + o;
    String schemeVar = "scheme" + o;

    if (null != statusFilter && !statusFilter.isEmpty()) {
      List<String> statusStrings = new ArrayList<>();
      for (TTIriRef status : statusFilter) {
        statusStrings.add("<" + status.getIri() + ">");
      }
      whereQl.append("?").append(subject).append(" im:status ?").append(statusVar).append(".\n");
      whereQl.append("VALUES ?").append(statusVar).append("{").append(String.join(" ", statusStrings)).append("}\n");
    }
    if (null != schemeFilter && !schemeFilter.isEmpty()) {
      List<String> schemeStrings = new ArrayList<>();
      for (TTIriRef scheme : schemeFilter) {
        schemeStrings.add("<" + scheme.getIri() + ">");
      }
      whereQl.append("?").append(subject).append(" im:scheme ?").append(schemeVar).append(".\n");
      whereQl.append("VALUES ?").append(schemeVar).append("{").append(String.join(" ", schemeStrings)).append("}\n");
    }
    if (query.isActiveOnly()) {
      whereQl.append("?").append(subject).append(" im:status im:Active.\n");
    }
  }

  public String getCountSparql(Set<TTIriRef> statusFilter, Set<TTIriRef> schemeFilter) throws QueryException {
    return getSelectSparql(this.query, statusFilter, schemeFilter, true, false);
  }

  private String escape(String text) {
    return text.replaceAll("[(\\-){}^\"/~\\\\]", " ").replaceAll("\\s+", " ").trim();
  }


  private void processMatch(StringBuilder selectQl, StringBuilder whereQl, String parent, Query query) throws QueryException {
    StringBuilder subselects = new StringBuilder();
    if (query.notExists()) {
      whereQl.append(tabs).append(" FILTER NOT EXISTS {\n");
    }
    String subject=null;
    if (query.getFrom() != null){
          subject = query.getFrom();
    }
    else if (query.getAs() != null)
      subject = query.getAs();
    else if (query.getParameter() != null) {
      subject = query.getParameter().replace("$", "");
      whereQl.append(" VALUES ").append("?").append(subject).append("{").append(getIriFromAlias(null, query.getParameter(), null, null)).append("}\n");
    }
    if (subject == null) subject=parent;
    if (query.getEntailment() != null) {
      if (query.getEntailment() == Entail.descendantsOrSelfOf) {
        o++;
        whereQl.append("?").append(subject).append(" <").append(IM.IS_A).append("> ?").append(subject).append(o).append(".\n");
        subject = subject + o;
      } else {
        throw new QueryException("Query entailment " + query.getEntailment() + " is not yet supported");
      }
    }
    if (query.getTypeOf() != null) {
      processTypeOf(whereQl, query.getTypeOf(), subject);
    }
    if (query.getIs() != null) {
      processMatchInstanceOf(query, whereQl, subject);
    }

    if (query.getAnd() != null) {
      for (int i = 0; i < query.getAnd().size(); i++) {
        Query subQuery = query.getAnd().get(i);
        if (subQuery.getAs() != null) {
          subselects.append("{").append(getSelectSparql(subQuery, false)).append("}\n");
        } else
          processMatch(selectQl, whereQl, subject, subQuery);
      }
    }
    else if (query.getOr() != null) {
      processOr(selectQl, whereQl, subject, query.getOr());
    }
    else {
      if (query.getIs()==null)
        setStatusSchemes(whereQl,subject);
    }

    o++;
    String object = "object" + o;
    String pathVariable = null;
    if (query.getPath() != null) {
      for (Path pathMatch : query.getPath()) {
        pathVariable = processPath(whereQl, subject, pathMatch);
      }
    }

    if (query.getWhere() != null) {
      processWhere(whereQl, subject, query.getWhere(), false);
    }
    if (query.getGraph() != null) {
      whereQl.append("}");
    }
    if (!subselects.toString().isEmpty())
      whereQl.append(subselects);
    if (query.notExists()) {
      whereQl.append("}\n");
    }
  }

  /**
   * Plain "is" branches are merged into one VALUES list per entailment type, rather than one UNION branch each,
   * as very large sets otherwise produce a union too deep for the SPARQL engine to parse/evaluate (StackOverflowError).
   */
  private void processOr(StringBuilder selectQl, StringBuilder whereQl, String subject, List<Query> ors) throws QueryException {
    Map<Entail, List<Node>> simpleIs = new LinkedHashMap<>();
    List<Query> complex = new ArrayList<>();
    for (Query or : ors) {
      if (isSimpleIsBranch(or))
        sortInstances(or.getIs(), simpleIs, new HashMap<>());
      else
        complex.add(or);
    }
    boolean first = true;
    for (Map.Entry<Entail, List<Node>> entry : simpleIs.entrySet()) {
      whereQl.append(first ? "{ \n" : "UNION {\n");
      first = false;
      processMatchIsNodes(whereQl, subject, Map.of(entry.getKey(), entry.getValue()), false);
      whereQl.append("}\n");
    }
    for (Query or : complex) {
      whereQl.append(first ? "{ \n" : "UNION {\n");
      first = false;
      processMatch(selectQl, whereQl, subject, or);
      setStatusSchemes(whereQl,subject);
      whereQl.append("}\n");
    }
  }

  private boolean isSimpleIsBranch(Query or) {
    Node is = or.getIs();
    if (is == null || is.getIri() == null) return false;
    if (is.getQuery() != null || is.getNodeRef() != null || is.getParameter() != null || is.getNode() != null || is.isExclude())
      return false;
    return or.getAnd() == null && or.getOr() == null && or.getWhere() == null && or.getPath() == null
      && or.getTypeOf() == null && or.getAs() == null && or.getFrom() == null && or.getParameter() == null
      && or.getEntailment() == null && or.getGraph() == null && !or.notExists();
  }

  private String processPath(StringBuilder whereQl, String subject, Path pathMatch) throws QueryException {
    if (pathMatch.isOptional()) {
      whereQl.append(tabs).append("OPTIONAL {\n");
    }
    String inverse = pathMatch.isInverse() ? "^" : "";
    String object = pathMatch.getAs();
    String predicate = getIriFromAlias(pathMatch.getIri(), pathMatch.getParameter(), pathMatch.getPathVariable(), null);
    if (inverse.equals("^") && predicate.startsWith("?"))
      throw new QueryException("Inverse processPath processMatch cannot have a variable as predicate");
    whereQl.append("?").append(subject).append(" ").append(inverse).append(predicate).append(" ?").append(object).append(".\n");
    if (pathMatch.getPath() != null) {
      for (Path path : pathMatch.getPath()) {
        object = processPath(whereQl, object, path);
      }
    }
    if (pathMatch.isOptional()) {
      whereQl.append("}\n");
    }
    return object;
  }

  private String getInReference(String subject, List<Node> nodes, Set<String> inSet) throws QueryException {
    String ref = null;
    for (Node node : nodes) {
      if (ref != null)
        throw new QueryException("in list cannot be longer than one if there are references");
      if (node.getQuery() != null) {
        if (node.getQuery().getAs() != null) {
          ref = node.getQuery().getAs();
        } else {
          o++;
          ref = "sub" + subject + o;
          node.getQuery().setNode(ref);
        }
      }
      if (node.getNodeRef() != null)
        ref = node.getNodeRef();
      if (node.getParameter() != null)
        inSet.add(iriFromAlias(node));
      if (node.getNode() != null)
        ref = node.getNode();
      else if (node.getIri() != null)
        inSet.add("<" + node.getIri() + ">");
    }
    return ref;
  }

  private void processMatchInstanceOf(Query query, StringBuilder whereQl, String subject) throws QueryException {
    Map<Entail, List<Node>> inTypes = new HashMap<>();
    Map<Entail, List<Node>> outTypes = new HashMap<>();
    sortInstances(query.getIs(), inTypes, outTypes);
    processMatchIsNodes(whereQl, subject, inTypes, false);
    if (!outTypes.isEmpty()) {
      processMatchIsNodes(whereQl, subject, outTypes, true);
    }
  }

  private void processMatchIsNodes(StringBuilder whereQl, String subject, Map<Entail, List<Node>> isTypes, boolean negation) throws QueryException {
    boolean first = true;
    if (negation) whereQl.append("Filter not exists {");
    boolean isUnion = (isTypes.size() > 1);
    for (Entail entail : isTypes.keySet()) {
      o++;
      String object = "instance" + o;
      List<Node> in = isTypes.get(entail);
      Set<String> inSet = new HashSet<>();
      String ref = getInReference(subject, in, inSet);
      if (ref != null)
        object = ref;
      else {
        o++;
        object = "instance" + o;
      }
      String inList = !inSet.isEmpty() ? String.join(" ", inSet) : null;
      if (first && isUnion)
        whereQl.append("{");
      else if (!first)
        whereQl.append("UNION {");
      first = false;
      if (entail == Entail.descendantsOrSelfOf) {
        processMatchIsDescendantsOrSelfOf(whereQl, subject, object, inList);
      } else if (entail == Entail.descendantsOf) {
        processMatchIsDescendantsOf(whereQl, subject, object, inList);
      } else if (entail == Entail.ancestorsOf) {
        processMatchIsAncestorOf(whereQl, subject, object, inList);
      } else if (entail == Entail.memberOf) {
        processMatchIsMemberOf(whereQl, subject, object, inList);
      } else
        processMatchEqual(whereQl, subject, inList);
      if (in.getFirst().getQuery() != null) {
        whereQl.append("{").append(getSelectSparql(in.getFirst().getQuery(), false)).append("}\n");
      }
      if (isUnion)
        whereQl.append("}\n");
    }
    if (negation) whereQl.append("}");
  }

  private void sortInstances(Node instance, Map<Entail, List<Node>> inTypes, Map<Entail, List<Node>> outTypes) {
    Entail entail = instance.getEntails();
    if (entail == null)
      entail= Entail.equal;
    if (instance.isExclude()) {
        outTypes.computeIfAbsent(entail, m -> new ArrayList<>()).add(instance);
    } else
        inTypes.computeIfAbsent(entail, m -> new ArrayList<>()).add(instance);
  }

  private void processMatchIsMemberOf(StringBuilder whereQl, String subject, String object, String inList) {
    whereQl.append("?").append(subject).append(" ^").append("<").append(IM.HAS_MEMBER).append("> ").append("?").append(object).append("\n");
    if (inList != null)
      whereQl.append("Values ").append("?").append(object).append(" {").append(inList).append(" }\n");

  }

  private void processMatchIsDescendantsOrSelfOf(StringBuilder whereQl, String subject, String object, String inList) {
    whereQl.append("?").append(subject).append(" im:isA ?").append(object).append(".\n");
    if (inList != null)
      whereQl.append("Values ").append("?").append(object).append(" {").append(inList).append(" }\n");
  }

  private void processMatchIsDescendantsOf(StringBuilder whereQl, String subject, String object, String inList) {
    whereQl.append("?").append(subject).append(" im:isA ?").append(object).append(".\n");
    if (inList != null) {
      whereQl.append("Values ").append("?").append(object).append(" {").append(inList).append(" }\n");
      whereQl.append("Filter (?").append(subject).append(" not in (").append(inList.replace(" ", ",")).append("))\n");
    }
  }

  private void processMatchIsAncestorOf(StringBuilder whereQl, String subject, String object, String inList) {
    o++;
    whereQl.append("?").append(subject).append(" ^im:isA ?").append(object).append(".\n");
    if (inList != null)
      whereQl.append("Values ").append("?").append(object).append(" {").append(inList).append(" }\n");
  }

  private void processMatchEqual(StringBuilder whereQl, String subject, String inList) {
    whereQl.append("?").append(subject).append(" rdf:type ?type.\n");
    whereQl.append("Values ?").append(subject).append(" {").append(inList).append(" }\n");
  }


  private void processMatchNotEqual(StringBuilder whereQl, String subject, String outList) {
    whereQl.append("Filter (?").append(subject);
    if (!outList.contains(" "))
      whereQl.append(" =").append(outList).append(")\n");
    else
      whereQl.append(" not in (").append(outList.replace(" ", ",")).append("))\n");
  }

  private void processTypeOf(StringBuilder whereQl, Node type, String subject) throws QueryException {
    String typeIris = iriFromAlias(type);
    Entail entail = type.getEntails();
    if (entail==Entail.descendantsOrSelfOf) {
      o++;
      String supertype = "supertype" + o;
      whereQl.append("?").append(subject).append(" im:isA ?").append(supertype).append(".\n");
      whereQl.append(" VALUES ?").append(supertype).append(" {").append(typeIris).append(" }\n");
    } else if (entail==Entail.descendantsOf) {
      o++;
      String supertype = "supertype" + o;
      whereQl.append("?").append(subject).append(" im:isA ?").append(supertype).append(".\n");
      whereQl.append(" VALUES ?").append(supertype).append(" {").append(typeIris).append(" }\n");
      whereQl.append("Filter (?").append(subject).append("!= ").append(typeIris).append(")\n");
    } else {
      if (typeIris.contains(" ")) {
        o++;
        String types = "types" + o;
        whereQl.append("?").append(subject).append(" rdf:type ").append(types).append(".\n");
        whereQl.append(" VALUES ?").append(types).append(" {").append(typeIris).append(" }\n");
      } else
        whereQl.append("?").append(subject).append(" rdf:type ").append(typeIris).append(".\n");
    }
  }

  /**
   * Proecesses the processWhere processWhere clause, the remaining processMatch clause including subqueries
   *
   * @param whereQl the string builder sparql
   * @param subject the parent subject passed to this processWhere clause
   * @param where   the processWhere clause
   */
  private void processWhere(StringBuilder whereQl, String subject, Where where, boolean isInRoleGroup) throws QueryException {
    if (where.getIs() != null && where.isNot()) {
      throw new QueryException("isNotIs not supported in a where clause");
    }
    if (where.isExists()) {
      whereQl.append("FILTER EXISTS {\n");
    }
    if (where.getNodeRef() != null) {
      subject = where.getNodeRef();
    }
    if (where.getSubjectVariable() != null) {
      subject = where.getSubjectVariable();
    }
    if (where.getSubjectParameter() != null) {
      subject = where.getSubjectParameter();
      whereQl.append("VALUES ?").append(subject).append(" {").append(resolveReference(where.getSubjectParameter(), queryRequest)).append("}\n");
    }
    if (where.isAnyRoleGroup() && !where.isInverse() && !isInRoleGroup) {
      whereQl.append("?").append(subject).append(" im:roleGroup ").append("?roleGroup").append(o).append(".\n");
      subject = "roleGroup" + o;
      o++;
    }
    if (where.isAnyRoleGroup() && where.isInverse() && !isInRoleGroup) {
      whereQl.append("?").append(subject).append(" ^im:roleGroup ").append("?roleGroup").append(o).append(".\n");
      subject = "roleGroup" + o;
      o++;
    }
    if (where.isRoleGroup() && !isInRoleGroup) {
      whereQl.append("?").append(subject).append(" im:roleGroup ").append("?roleGroup").append(".\n");
      subject = "roleGroup";
      processNestedWheres(where, whereQl, subject, true);
      return;
    }
    if (where.getIri() != null || where.getParameter() != null || where.getPropertyVariable() != null) {
      if (where.getIsNull()) {
        whereQl.append(tabs).append(" FILTER NOT EXISTS {\n");
      }
      processWhereProperty(whereQl, subject, where);
      if (where.getIs() != null) {
        processWhereIs(whereQl, where);
      } else if (where.getValue() != null) {
        whereValue(whereQl, where);
      } else if (where.getAs() != null) {
        whereQl.append(" ?").append(where.getAs()).append(".\n");
      } else {
        o++;
        whereQl.append(" ?").append(subject).append("o").append(o);
      }
      if (where.getIsNull()) {
        whereQl.append("}\n");
      }
      if (where.getExcludeProperty() != null) {
        for (IriLD exclude : where.getExcludeProperty()) {
          whereQl.append("FILTER (?").append(where.getPropertyVariable()).append(" !=<").append(exclude.getIri()).append(">)\n");
        }
      }
    }
    processNestedWheres(where, whereQl, subject, isInRoleGroup);
    if (where.isExists()) {
      whereQl.append("}\n");
    }
  }

  private void processWhereProperty(StringBuilder whereQl, String subject, Where where) throws QueryException {
    if (where.getIri() != null && where.getParameter() != null) {
      throw new QueryException("Cannot have both iri and parameter in a where clause");
    }
    String propertyIris;
    String propertyVariable = where.getPropertyVariable();
    if (where.getPropertyList() != null) {
      propertyIris = String.join(" ", where.getPropertyList().stream().map(p -> "<" + p.getIri() + ">").toList());
    } else propertyIris = iriFromAlias(where);
    String inverse = where.isInverse() ? "^" : "";
    o++;
    Entail entail= where.getEntails();
    if (where.isInverse() && (where.getParameter() != null || where.getPropertyVariable() != null || entail== Entail.descendantsOrSelfOf
      || entail==Entail.ancestorsOf || entail==Entail.descendantsOf)) {
      throw new QueryException("Inverse propertyPath and parameters or variables or entailments are not supported\"");
    }

    if (entail == Entail.descendantsOrSelfOf) {
      if (propertyIris == null)
        throw new QueryException("Descendants or self of requires a property IRI");
      String superProperty = "superProperty" + o;
      if (propertyVariable == null)
        propertyVariable = "property" + o;
      whereQl.append("VALUES ?").append(superProperty).append(" {").append(propertyIris).append("}").append("\n.");
      whereQl.append("?").append(propertyVariable).append(" im:isA ?").append(superProperty).append(".\n");
      whereQl.append("?").append(subject).append(" ?").append(propertyVariable);
    } else if (entail == Entail.descendantsOf) {
      if (propertyIris == null)
        throw new QueryException("Ancestors or self of requires a property IRI");
      String subProperty = "subProperty" + o;
      if (propertyVariable == null)
        propertyVariable = "property" + o;
      whereQl.append("VALUES ?").append(subProperty).append(" {").append(propertyIris).append("}").append("\n.");
      whereQl.append("?").append(subProperty).append(" im:isA ?").append(propertyVariable);
      whereQl.append("?").append(subject).append(" ?").append(propertyVariable);
    } else if (propertyIris != null && propertyVariable == null) {
      whereQl.append("?").append(subject).append(" ").append(inverse).append(propertyIris);
    } else if (propertyIris != null) {
      whereQl.append("VALUES ?").append(propertyVariable).append(" {").append(propertyIris).append("}").append("\n");
      whereQl.append("?").append(subject).append(" ?").append(propertyVariable);
    } else {
      whereQl.append("?").append(subject).append(" ?").append(propertyVariable.replace(" ", "|"));

    }
  }

  private void processNestedWheres(Where where, StringBuilder whereQl, String subject, boolean isInRoleGroup) throws QueryException {
    if (where.getAnd() != null) {
      for (Where and : where.getAnd()) {
        processWhere(whereQl, subject, and, isInRoleGroup);
      }
    }
    if (where.getOr() != null) {
      whereQl.append("{\n");
      int i = -1;
      for (Where or : where.getOr()) {
        i++;
        if (i == 0) whereQl.append("{\n");
        else whereQl.append(" UNION {\n");
        processWhere(whereQl, subject, or, isInRoleGroup);
        whereQl.append("}\n");
      }
      whereQl.append("}\n");
    }
  }

  private void processWhereIs(StringBuilder whereQl, Where where) throws QueryException {

    List<Node> in = where.getIs();
    boolean subTypes = false;
    boolean superTypes = false;
    boolean membersOf = false;
    for (Node item : in) {
      Entail entail = item.getEntails();
      if (entail == Entail.descendantsOrSelfOf || entail == Entail.descendantsOf) {
        subTypes = true;
        break;
      }
      else if (entail == Entail.memberOf) {
        membersOf= true;
        break;
      }
      else if (entail == Entail.ancestorsOf) {
        superTypes = true;
        break;
      }
    }

    String nodeRef = in.getFirst().getNodeRef() != null ? in.getFirst().getNodeRef() : null;
    String parameter = in.getFirst().getParameter() != null ? in.getFirst().getParameter() : null;
    List<String> inList = new ArrayList<>();
    for (Node iri : in) {
      inList.add(iriFromAlias(iri));
    }
    String inString = String.join(" ", inList);
    o++;
    String object = nodeRef != null ? nodeRef : parameter != null ? parameter.replace("$", "") : "object" + o;
    if (subTypes) {
      String superObject = "super" + o;
      whereQl.append(" ?").append(object).append(".\n");
      whereQl.append(" ?").append(object).append(" im:isA ?").append(superObject).append(".\n");
      whereQl.append("VALUES ?").append(superObject).append(" { ").append(inString).append("}").append("\n");
    } else if (superTypes) {
      String subObject = "sub" + o;
      whereQl.append(" ?").append(object).append(".\n");
      whereQl.append(" ?").append(subObject).append(" im:isA ?").append(object).append(".\n");
      whereQl.append("VALUES ?").append(subObject).append(" { ").append(inString).append("}").append("\n");
    } else if (membersOf) {
      String memberObject = "member" + o;
      whereQl.append(" ?").append(object).append(".\n");
      whereQl.append(" ?").append(object).append(" ^").append("<").append(IM.HAS_MEMBER).append("> ?").append(memberObject).append(".\n");
      whereQl.append("VALUES ?").append(memberObject).append(" { ").append(inString).append("}").append("\n");
    } else {
      if (inString.contains(" ")) {
        whereQl.append(" ?").append(object).append(".\n");
        whereQl.append("VALUES ?").append(object).append(" { ").append(inString).append("}").append("\n");
      } else
        whereQl.append(" ").append(inString).append(".\n");
    }
  }

  private void whereValue(StringBuilder whereQl, Where where) {
    String comp = where.getOperator() != null ? where.getOperator().getValue() : Operator.eq.getValue();
    o++;
    String object = "value" + o;
    whereQl.append(" ?").append(object);
    whereQl.append("Filter (?").append(object).append(comp).append(" ");
    whereQl.append(convertValue(where));
    whereQl.append(")\n");
  }

  private String convertValue(Where value) {
    return "\"" + value.getValue() + "\"";
  }


  private void processReturn(StringBuilder selectQl, StringBuilder whereQl,
                             Return property, String parentObject) throws QueryException {
    if (property.getPropertyRef() != null) {
      selectQl.append(" ?").append(property.getPropertyRef());
    }
    if (property.getPathRef() != null) {
      selectQl.append(" ?").append(property.getPathRef());
    }
    if (property.getNodeRef() != null && property.getIri() == null) {
      selectQl.append(" ?").append(property.getNodeRef());
    }
    if (property.getIri() != null) {
      String subject = property.getNodeRef() != null ? property.getNodeRef() : parentObject;
      String as = property.getAs().replace(" ", "");
      whereQl.append("OPTIONAL {").append(" ?").append(subject);
      String inverse = property.isInverse() ? "^" : "";
      whereQl.append(" ").append(inverse).append(iriFromString(property.getIri()));
      whereQl.append(" ?").append(as).append(".\n");
      selectQl.append(" ?").append(as);
      whereQl.append("}\n");
    }
    if (property.getReturn() != null) {
      for (Return returnProperty : property.getReturn()) {
        processReturn(selectQl, whereQl, returnProperty, parentObject);
      }
    }
  }


  private void orderGroupLimit(StringBuilder selectQl, Query clause, boolean countOnly, boolean highestUsage) throws QueryException {
    if (null != clause.getGroupBy()) {
      selectQl.append("Group by ");
      for (GroupBy property : clause.getGroupBy()) {
        if (property.getPropertyRef() != null) {
          selectQl.append(" ?").append(property.getPropertyRef());
        }
      }
    }
    if (null != clause.getOrderBy() && !countOnly && null != clause.getOrderBy().getProperty()) {
      generateOrderBy(selectQl, clause);
    }

    if (null != queryRequest.getPage() && queryRequest.getTextSearch() == null) {
      if (queryRequest.getPage().getPageSize() > 0) {
        selectQl.append("LIMIT ").append(queryRequest.getPage().getPageSize()).append("\n");
        if (queryRequest.getPage().getPageNumber() > 0)
          selectQl.append("OFFSET ").append((queryRequest.getPage().getPageNumber() - 1) * (queryRequest.getPage().getPageSize())).append("\n");
      }
    }
  }

  private void generateOrderBy(StringBuilder selectQl, Query clause) throws QueryException {
    selectQl.append("Order by ");
    for (OrderDirection order : clause.getOrderBy().getProperty()) {
      if (null != order.getDirection() && order.getDirection().equals(Order.descending))
        selectQl.append("DESC(");
      else
        selectQl.append("ASC(");
      if (null != order.getIri()) selectQl.append("?").append(order.getIri());
      else if (null != order.getVariable()) selectQl.append("?").append(order.getVariable());
      else throw new QueryException("Order by missing identifier: iri / valueVariable");
      selectQl.append(")");
    }
    if (null == queryRequest.getPage() && clause.getOrderBy().getLimit() > 0) {
      selectQl.append("LIMIT ").append(clause.getOrderBy().getLimit()).append("\n");
    } else {
      selectQl.append("\n");
    }
  }

  public String iriFromAlias(Where alias) throws QueryException {
    return getIriFromAlias(alias.getIri(), alias.getParameter(), null, null);
  }

  private String getIriFromAlias(String id, String parameter, String variable, String valueRef) throws QueryException {
    if (null == id) {
      if (null != parameter) {
        return iriFromString(resolveReference(parameter, queryRequest));
      } else if (null != variable) {
        return "?" + variable;
      } else if (null != valueRef) {
        return "?" + valueRef;
      } else return null;
    } else
      return (iriFromString(id));
  }

  public String iriFromAlias(Node alias) throws QueryException {
    return getIriFromAlias(alias.getIri(), alias.getParameter(), alias.getNode(), null);
  }


  public String getUpdateSparql() throws QueryException {
    StringBuilder updateQl = new StringBuilder();
    StringBuilder whereQl = new StringBuilder();
    whereQl.append("WHERE { ");
    for (Query query : update.getMatch()) {
      processMatch(updateQl, whereQl, "entity", query);
    }
    if (update.getDelete() != null) {
      updateQl.append("DELETE { ");
      for (Delete delete : update.getDelete()) {
        delete(updateQl, whereQl, delete);
      }
      updateQl.append("}");
    }
    updateQl.append("\n");

    whereQl.append("}");

    updateQl.append(whereQl).append("\n");
    return updateQl.toString();

  }


  private void delete(StringBuilder updateQl, StringBuilder whereQl, Delete delete) throws QueryException {
    if (delete.getSubject() == null)
      updateQl.append("?").append("entity");
    if (delete.getPredicate() != null) {
      updateQl.append(" ").append(iriFromAlias(delete.getPredicate()));
      if (delete.getObject() != null) {
        updateQl.append(" ").append(iriFromAlias(delete.getObject())).append(".\n");
      } else {
        o++;
        updateQl.append(" ").append("?object").append(o).append(".\n");
        whereQl.append("?").append("entity").append(" ").append(iriFromAlias(delete.getPredicate())).append(" ").append(o).append("\n");
      }
    } else {
      o++;
      updateQl.append(" ").append("?predicate").append(o).append(" ?object").append(o).append(".\n");
      whereQl.append("?").append("entity").append(" ?predicate").append(o).append(" ?object").append(o).append(".\n");
    }
  }

}
