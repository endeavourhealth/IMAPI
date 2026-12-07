package org.endeavourhealth.imapi.transforms;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.Setter;
import org.endeavourhealth.imapi.model.imq.*;
import org.endeavourhealth.imapi.model.tripletree.TTArray;
import org.endeavourhealth.imapi.queryengine.LogicOptimizer;
import org.endeavourhealth.imapi.logic.service.QueryService;
import org.endeavourhealth.imapi.model.customexceptions.EQDException;
import org.endeavourhealth.imapi.queryengine.QueryValidator;
import org.endeavourhealth.imapi.transforms.eqd.EQDOCCriterion;
import org.endeavourhealth.imapi.transforms.eqd.EQDOCFolder;
import org.endeavourhealth.imapi.transforms.eqd.EQDOCReport;
import org.endeavourhealth.imapi.transforms.eqd.EnquiryDocument;
import org.endeavourhealth.imapi.model.tripletree.TTDocument;
import org.endeavourhealth.imapi.model.tripletree.TTEntity;
import org.endeavourhealth.imapi.model.tripletree.TTLiteral;
import org.endeavourhealth.imapi.vocabulary.IM;
import org.endeavourhealth.imapi.vocabulary.NAMESPACE;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.*;

import static org.endeavourhealth.imapi.model.tripletree.TTIriRef.iri;

public class EqdToIMQ {
  protected static final Set<String> gmsPatients = new HashSet<>();
  protected static final Map<String, TTEntity> definitionToEntity = new HashMap<>();
  protected static final Map<String, TTEntity> setIriToEntity = new HashMap<>();
  protected static final Map<String, String> versionMap = new HashMap<>();
  private static final Logger log = LoggerFactory.getLogger(EqdToIMQ.class);
  @Getter
  private static final Map<String, String> autoNamedSets = new HashMap<>();
  @Getter
  private static final Map<String, String> autoNamedClauses = new HashMap<>();
  @Getter
  private static final Map<String, Query> baseQueries = new HashMap<>();
  @Getter
  private static Integer setNumber;
  @Setter
  @Getter
  private static Map<String, EQDOCCriterion> libraryItems;
  private static Map<String, TTEntity> libraryRefsets;
  @Getter
  private static Map<String, TTEntity> inlineSets = new HashMap<>();
  private final Map<String, Query> criteriaLibrary = new HashMap<>();
  private final Map<String, Integer> criteriaLibraryCount = new HashMap<>();
  private final Map<String, Set<String>> libraryUsedIn = new HashMap<>();
  private final ObjectMapper mapper = new ObjectMapper();
  private final QueryService queryService = new QueryService();
  private final boolean versionIndependent;
  private NAMESPACE namespace;
  private EqdResources resources;
  private TTDocument document;
  @Getter
  private String singleEntity;


  public EqdToIMQ(boolean versionIndependent) {
    this.versionIndependent = versionIndependent;
    gmsPatients.add("c8d3ca80-ba23-418b-8cef-e5afac42764e");
    gmsPatients.add("71154095-0C58-4193-B58F-21F05EA0BE2F");
    gmsPatients.add("DA05DBF2-72AB-41A3-968F-E4A061F411A4");
    gmsPatients.add("591C5738-2F6B-4A6F-A2B3-05FA538A1B3B");
  }

  public static void setLibraryRefsets(Map<String, TTEntity> libraryRefsets) {
    EqdToIMQ.libraryRefsets = libraryRefsets;
  }

  public static Map<String, TTEntity> getLibraryRefsets() {
    return libraryRefsets;
  }

  public static void addInlineSets(String setIri, TTEntity entity) {
    inlineSets.put(setIri, entity);
  }


  public static void incrementSetNumber() {
    if (setNumber == null) {
      setNumber = 1;
    } else {
      setNumber = setNumber + 1;
    }

  }

  public static String getId(EQDOCReport report) {
    return report.getId();
  }

  public EqdToIMQ setSingleEntity(String singleEntity) {
    this.singleEntity = singleEntity;
    return this;
  }


  public void convertEQD(TTDocument document, EnquiryDocument eqd, Properties dataMap, NAMESPACE namespace) throws IOException, QueryException, EQDException {
    this.document = document;
    this.resources = new EqdResources(document, dataMap, namespace);
    this.namespace = namespace;
    findGmsPatientReports(eqd);
    if (singleEntity == null) {
      this.addReportNames(eqd);
      this.convertFolders(eqd);
      this.setVersionMap(eqd);
      this.convertReports(eqd);
      createLibrary();
      createBaseQueries();
    } else {
      this.addReportNames(eqd);
      this.setVersionMap(eqd);
      for (EQDOCReport eqReport : eqd.getReport()) {
        boolean found = false;
        String versionIndependentId = eqReport.getVersionIndependentGUID();
        if (versionIndependentId != null && versionIndependentId.equals(this.singleEntity)) found = true;
        if (eqReport.getId() != null && eqReport.getId().equals(this.singleEntity)) found = true;
        if (found) {
          log.info(eqReport.getName() + " found");
          TTEntity qry = this.convertReport(eqReport);
          if (eqReport.getVersionIndependentGUID() != null) {
            qry.setIri(this.namespace + eqReport.getVersionIndependentGUID());
            Query query = qry.get(IM.DEFINITION).asLiteral().objectValue(Query.class);
            query.setIri(qry.getIri());
            qry.set(IM.DEFINITION, TTLiteral.literal(query));
          }
          if (qry != null) {
            List<TTEntity> splitQueries = splitQuery(qry);
            for (TTEntity splitQuery : splitQueries) {
              this.document.addEntity(splitQuery);
            }
          }
        }
      }
    }
    // addLibraryEntities();
    // assignLibraryClauses();
  }

  private void setVersionMap(EnquiryDocument eqd) {
    if (!versionIndependent)
      versionMap.clear();
    else {
      for (EQDOCReport eqReport : eqd.getReport()) {
        String id = eqReport.getId();
        String persistentId = eqReport.getVersionIndependentGUID();
        if (persistentId != null) {
          versionMap.put(id, persistentId);
        }
      }
    }
  }

  private void assignLibraryClauses() throws JsonProcessingException {
    for (TTEntity entity : this.document.getEntities()) {
      if (entity.isType(iri(IM.QUERY))) {
        Query query = entity.get(IM.DEFINITION).asLiteral().objectValue(Query.class);
        if (query.getRule() != null) {
          for (Query rule : query.getRule()) {
            assignLibraryClausesToRule(rule);
          }
        }
        entity.set(IM.DEFINITION, TTLiteral.literal(query));
      }
    }
  }

  private void assignLibraryClausesToRule(Query rule) throws JsonProcessingException {
    for (List<Query> queries : Arrays.asList(rule.getAnd(), rule.getOr())) {
      if (queries != null) {
        for (Query query : queries) {
          if (query.getIs() == null) {
            Query logicalQuery = new LogicOptimizer().getLogicalMatch(query);
            String libraryIri = namespace + "Clause_" + (mapper.writeValueAsString(logicalQuery).hashCode());
            if (criteriaLibrary.containsKey(libraryIri) && criteriaLibraryCount.get(libraryIri) > 1) {
              query.setIri(libraryIri);
            }
          }
        }
      }
    }
  }


  private void createBaseQueries() throws JsonProcessingException {
    for (Map.Entry<String, Query> entry : baseQueries.entrySet()) {
      String hash = entry.getKey();
      Query query = entry.getValue();
      String name = autoNamedClauses.get(hash);
      if (name == null)
        name = "Base query";
      query.setName(name);
      TTEntity entity = new TTEntity()
        .setIri(namespace + hash)
        .addType(iri(IM.QUERY))
        .setScheme(iri(namespace))
        .setName(name)
        .set(iri(IM.DEFINITION), TTLiteral.literal(query));
      document.addEntity(entity);
    }
  }


  private void createLibrary() throws JsonProcessingException {
    for (TTEntity entity : this.document.getEntities()) {
      if (entity.isType(iri(IM.QUERY))) {
        createLibrary(entity.getIri(), entity.get(IM.DEFINITION).asLiteral().objectValue(Query.class));
      }
    }
    for (Map.Entry<String, Query> entry : criteriaLibrary.entrySet()) {
      String libraryIri = entry.getKey();
      Query query = entry.getValue();
      if (criteriaLibraryCount.get(libraryIri) > 1) {
        TTEntity entity = new TTEntity()
          .setIri(libraryIri)
          .addType(iri(IM.QUERY))
          .setScheme(iri(namespace))
          .setName(query.getName())
          .set(iri(IM.DEFINITION), TTLiteral.literal(query));
        document.addEntity(entity);
      }
    }
  }

  private void createLibrary(String queryIri, Query query) throws JsonProcessingException {
    if (query.getRule() == null) return;
    for (Query rule : query.getRule()) {
      if (rule.getIs() == null) {
        for (List<Query> queries : Arrays.asList(rule.getAnd(), rule.getOr())) {
          if (queries != null) {
            for (Query subQuery : queries) {
              if (subQuery.getIs() == null && !LogicOptimizer.isLinkedMatch(subQuery)) {
                if (subQuery.getName() != null) {
                  Query logicalQuery = new LogicOptimizer().getLogicalMatch(subQuery);
                  addLibraryItem(queryIri, subQuery, logicalQuery);
                }
              }
            }
          }
        }
      }
    }
  }

  private void addLibraryItem(String queryIri, Query query, Query logicalQuery) throws JsonProcessingException {
    String libraryIri = namespace + "Clause_" + (mapper.writeValueAsString(logicalQuery).hashCode());
    criteriaLibrary.putIfAbsent(libraryIri, query);
    criteriaLibraryCount.putIfAbsent(libraryIri, 1);
    libraryUsedIn.computeIfAbsent(libraryIri, r -> new HashSet<>()).add(queryIri);
    criteriaLibraryCount.put(libraryIri, criteriaLibraryCount.get(libraryIri) + 1);
  }


  private void addReportNames(EnquiryDocument eqd) {
    for (EQDOCReport eqReport : eqd.getReport()) {
      if (eqReport.getId() != null) {
        this.resources.reportNames.put(eqReport.getId(), eqReport.getName());
      }
      if (eqReport.getName() != null && eqReport.getName().equals("All currently registered patients")) {
        gmsPatients.add(eqReport.getId());
      }
    }

  }


  private void convertReports(EnquiryDocument eqd) throws IOException, QueryException, EQDException {
    for (EQDOCReport eqReport : eqd.getReport()) {
      if (eqReport.getId() == null) {
        throw new EQDException("No report id");
      }
      if (eqReport.getName() == null) {
        throw new EQDException("No report name");
      }
      log.info(eqReport.getName());
      TTEntity qry = this.convertReport(eqReport);
      if (qry != null) {
        List<TTEntity> splitQueries = splitQuery(qry);
        for (TTEntity splitQuery : splitQueries) {
          this.document.addEntity(splitQuery);
        }
      }
    }

    if (this.document.getEntities() != null) {
      for (TTEntity report : this.document.getEntities()) {
        if (report.get(IM.DEFINITION) != null) {
          Query query = report.get(IM.DEFINITION).asLiteral().objectValue(Query.class);
          this.checkGms(query,report);
          queryService.checkDependency(report,query);
          report.set(IM.DEFINITION.asIri(), TTLiteral.literal(query));
        }
      }
    }

  }

  private List<TTEntity> splitQuery(TTEntity queryEntity) throws JsonProcessingException {
    List<TTEntity> splitQueries = new ArrayList<>();

    Integer clauseCount = this.getClauseCount(queryEntity.get(IM.DEFINITION).asLiteral().objectValue(Query.class));
    if (clauseCount < 40) {
      splitQueries.add(queryEntity);
      return splitQueries;
    }
    collectQueries(queryEntity, splitQueries);
    return splitQueries;
  }




  private void collectQueries(TTEntity queryEntity, List<TTEntity> splitQueries) throws JsonProcessingException {
    splitQueries.add(queryEntity);
    Query query = queryEntity.get(IM.DEFINITION).asLiteral().objectValue(Query.class);
    Query mainQuery = queryEntity.get(IM.DEFINITION).asLiteral().objectValue(Query.class);
    mainQuery.setRule(null);
    mainQuery.addRule(query.getRule().getFirst());
    String parentIri = query.getIs().getIri();
    String mainQueryIri = queryEntity.getIri();
    for (int ruleNumber = 1; ruleNumber < query.getRule().size(); ruleNumber++) {
      Query rule = query.getRule().get(ruleNumber);
      if (rule.getAnd()!=null || rule.getOr()!=null) {
        TTEntity subEntity = createSubQuery(rule, ruleNumber, parentIri, queryEntity.getName(), splitQueries,mainQueryIri);
        Query newRule= new Query()
          .setIs(new Node().setIri(subEntity.getIri()).setCohort(true).setName(subEntity.getName()))
          .setIfTrue(rule.getIfTrue())
          .setIfFalse(rule.getIfFalse());
        mainQuery.addRule(newRule);
        if (rule.getIfTrue()==RuleAction.NEXT&&rule.getIfFalse()==RuleAction.REJECT) {
          parentIri= newRule.getIs().getIri();
        }
      }
      else mainQuery.addRule(rule);
    }
    queryEntity.set(IM.DEFINITION, TTLiteral.literal(mainQuery));
  }

  private TTEntity createSubQuery(Query rule, int ruleNumber, String parentIri, String parentName,
                                  List<TTEntity> splitQueries,
                                  String mainQueryIri) throws JsonProcessingException {
    TTEntity subQueryEntity = createQueryEntity(splitQueries, ruleNumber,parentIri,parentName,mainQueryIri);
    Query subQuery= subQueryEntity.get(IM.DEFINITION).asLiteral().objectValue(Query.class);
    if (rule.getAnd() != null) {
      subQuery.getAnd().addAll(rule.getAnd());
    }
    else if (rule.getOr() != null) {
      Query and= new Query();
      subQuery.addAnd(and);
      and.setOr(rule.getOr());
    }
    subQueryEntity.set(IM.DEFINITION, TTLiteral.literal(subQuery));
    return subQueryEntity;
  }



  private TTEntity createQueryEntity(List<TTEntity> splitQueries, int ruleNumber,String parentIri,
                                     String parentName,
                                     String mainQueryIri) throws JsonProcessingException {
    TTEntity queryEntity= new TTEntity();
    String iri=namespace+"SUBQ_Rule_"+(ruleNumber+1)+"_"+
      (mainQueryIri.substring(mainQueryIri.lastIndexOf("#")+1));
    queryEntity.setIri(iri);
    queryEntity.setScheme(iri(namespace));
    queryEntity.addType(iri(IM.QUERY));
    queryEntity.setName("Rule " + (ruleNumber+1)+" +of "+parentName);
    splitQueries.add(queryEntity);
    Query query= new Query();
    query.setTypeOf(NAMESPACE.IM+"Patient");
    query.setIri(queryEntity.getIri());
    query.addAnd(new Query()
      .setIs(new Node()
        .setIri(parentIri)
        .setCohort(true)));
    queryEntity.set(IM.DEFINITION, TTLiteral.literal(query));
    return queryEntity;
  }

  private Integer getClauseCount(Query query) {
    int count=0;
    for (List<Query> queries : Arrays.asList(query.getAnd(), query.getOr(),query.getRule())) {
      if (queries != null) {
        for (Query subQuery : queries) {
          count++;
          count=count+this.getClauseCount(subQuery);
          if (subQuery.getThen() != null) {
            count++;
            count=count+this.getClauseCount(subQuery.getThen());
          }
        }
      }
    }
    return count;

  }

  private void findGmsPatientReports(EnquiryDocument eqd) {
    for (EQDOCReport report : eqd.getReport()) {
      if (report.getName().toLowerCase().contains("all currently registered patients")) {
        gmsPatients.add(report.getId());
        if (report.getVersionIndependentGUID() != null) {
          gmsPatients.add(report.getVersionIndependentGUID());
        }
      }
    }
  }


  private void checkGms(Query query,TTEntity report) {
    if (query.getRule() != null) {
      for (Query subQuery : query.getRule()) {
        this.checkGmsClause(subQuery,report);
      }
    }

    if (query.getColumnGroup() != null) {
      for (Query subQuery : query.getColumnGroup()) {
        this.checkGmsClause(subQuery,report);
      }
    }

  }

  private void checkGmsClause(Query query,TTEntity report) {
    if (query.getIs() != null) {
      Node node = query.getIs();
      if (gmsPatients.contains(node.getIri())) {
        String oldIri= node.getIri();
        node.setIri(NAMESPACE.IM + "Q_RegisteredGMS").setName("Registered and GP for GMS services on the reference date");
        TTArray dependents = report.get(iri(IM.DEPENDENT_ON));
        if (dependents != null) {
          dependents.remove(iri(oldIri));
          report.addObject(iri(IM.DEPENDENT_ON), iri(node.getIri()));
        }
      }
    }
  }

  private void convertFolders(EnquiryDocument eqd) throws EQDException {
    List<EQDOCFolder> eqFolders = eqd.getReportFolder();
    if (eqFolders != null) {
      for (EQDOCFolder eqFolder : eqFolders) {
        if (eqFolder.getId() == null) {
          throw new EQDException("No folder id");
        }
        if (this.singleEntity == null || eqFolder.getId().equals(this.singleEntity)) {
          if (eqFolder.getName() == null) {
            throw new EQDException("No folder name");
          }

          TTEntity folder = (new TTEntity()).setIri(this.namespace + eqFolder.getId()).addType(iri(IM.FOLDER)).setName(eqFolder.getName());
          folder.setScheme(iri(namespace));
          if (eqFolder.getParentFolder() != null) {
            folder.addObject(iri(IM.IS_CONTAINED_IN), iri(this.namespace + eqFolder.getParentFolder()));
          }

          this.document.addEntity(folder);
        }
      }
    }

  }

  public TTEntity convertReport(EQDOCReport eqReport) throws IOException, QueryException, EQDException {
    this.resources.setActiveReport(eqReport.getId());
    this.resources.setActiveReportName(eqReport.getName());
    this.resources.setMatchCounter(0);
    LogicOptimizer.clearAsMap();
    String id = getId(eqReport);
    if (versionMap.containsKey(id)) {
      id = versionMap.get(id);
    }
    TTEntity queryEntity = new TTEntity();
    queryEntity.setIri(this.namespace + id);
    queryEntity.setName(eqReport.getName());
    queryEntity.setScheme(iri(this.namespace));
    resources.setQueryEntity(queryEntity);
    queryEntity.setDescription(eqReport.getDescription().replace("\n", "<p>"));
    if (eqReport.getFolder() != null) {
      queryEntity.addObject(iri(IM.IS_CONTAINED_IN), iri(this.namespace + eqReport.getFolder()).setName(eqReport.getName()));
    }

    Query qry = new Query();
    qry.setIri(queryEntity.getIri());
    qry.setName(queryEntity.getName());
    if (eqReport.getPopulation() != null) {
      queryEntity.addType(iri(IM.QUERY));
      qry = (new EqdPopToIMQ()).convertPopulation(eqReport, qry, this.resources);
    } else if (eqReport.getListReport() != null) {
      queryEntity.addType(iri(IM.QUERY));
      (new EqdListToIMQ()).convertReport(eqReport, this.document, qry, this.resources);
    } else if (eqReport.getAuditReport() != null) {
      qry= null;
      System.err.println("Audit reports not supported");
    } else if (eqReport.getAggregateReport() != null) {
      System.err.println("Aggregate reports not supported");
      return null;
    }

    if (qry == null) {
      return null;
    } else {
      new QueryValidator().validateQuery(qry);
      //flattenRules(qry);
      new QueryService().checkDependency(queryEntity,qry);
      queryEntity.addType(iri(IM.QUERY));
      if (qry.getColumnGroup() != null && !eqReport.getName().toLowerCase().contains("report")) {
        queryEntity.setName(eqReport.getName() + " -report");
        eqReport.setName(eqReport.getName() + " -report");
      }

      //this.flattenRules(qry);
      //(new LogicOptimizer()).resolveLogic(qry, DisplayMode.ORIGINAL);
      queryEntity.set(iri(IM.DEFINITION), TTLiteral.literal(qry));
      return queryEntity;
    }
  }

  private void flattenRules(Query qry) {
    if (qry.getRule() != null) {
      for (Query rule : qry.getRule()) {
        flattenMatch(rule);
      }
    }
  }

  private void flattenMatch(Query query) {
    if (query.getOr() != null) {
      for (Query subQuery : query.getOr()) {
        flattenMatch(subQuery);
      }
    } else if (query.getAnd() != null) {
      List<Query> flatAnds = new ArrayList<>();
      flattenAnds(query, flatAnds);
      if (!flatAnds.isEmpty()) query.setAnd(flatAnds);
    }
  }

  private void flattenAnds(Query query, List<Query> flatAnds) {
    for (Query subQuery : query.getAnd()) {
      if (subQuery.getAnd() == null) {
        flatAnds.add(subQuery);
        flattenMatch(subQuery);
      } else {
        flattenAnds(subQuery, flatAnds);
      }
    }
  }
}