package org.endeavourhealth.imapi.logic.reasoner;

import com.fasterxml.jackson.core.JsonProcessingException;
import lombok.extern.slf4j.Slf4j;
import org.endeavourhealth.imapi.dataaccess.EntityRepository;
import org.endeavourhealth.imapi.dataaccess.SetRepository;
import org.endeavourhealth.imapi.model.iml.Concept;
import org.endeavourhealth.imapi.model.imq.Node;
import org.endeavourhealth.imapi.model.imq.Query;
import org.endeavourhealth.imapi.model.imq.QueryException;
import org.endeavourhealth.imapi.model.tripletree.TTBundle;
import org.endeavourhealth.imapi.model.tripletree.TTIriRef;
import org.endeavourhealth.imapi.queryengine.SparqlOptimizer;
import org.endeavourhealth.imapi.vocabulary.GRAPH;
import org.endeavourhealth.imapi.vocabulary.IM;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.Arrays.asList;
import static org.endeavourhealth.imapi.model.tripletree.TTIriRef.iri;
import static org.endeavourhealth.imapi.vocabulary.VocabUtils.asHashSet;

@Slf4j
public class SetMemberGenerator {
  private final EntityRepository entityRepository = new EntityRepository();
  private final SetRepository setRepo = new SetRepository();

  public void generateAllSetMembers(GRAPH insertGraph) throws JsonProcessingException, QueryException {
    log.info("Getting value sets....");
    //First get the list of sets that dont have members already expanded
    Set<String> sets = setRepo.getSets();
    //for each set get their definition
    for (String iri : sets) {
      if (entityRepository.hasPredicates(iri, asHashSet(IM.ENTAILED_MEMBER, IM.DEFINITION))) {
        generateMembers(iri, insertGraph);
      }
    }
  }


  public void generateMembers(String iri, GRAPH insertGraph) throws QueryException, JsonProcessingException {
    TTBundle setDefinition = entityRepository.getEntityPredicates(iri, asHashSet(IM.DEFINITION));
    if (setDefinition.getEntity().get(iri(IM.DEFINITION)) == null) {
      Set<Concept> members = setRepo.getExpansionFromEntailedMembers(iri); //might be an instance member definition
      if (!members.isEmpty()) {
        log.info("Expanding members {}", iri);
        setRepo.updateMembers(iri, members, insertGraph);
      }
      setRepo.updateMemberCount(iri);
    } else {
      log.info("Expanding from definition {}", iri);
      Query query = setDefinition.getEntity().get(iri(IM.DEFINITION)).asLiteral().objectValue(Query.class);
      new SparqlOptimizer().optimizeQuery(query);
      Set<TTIriRef> schemes = getSchemesFromQuery(query);
      Set<Concept> members = setRepo.getMembersFromDefinition(query,schemes);
      setRepo.updateMembers(iri, members, insertGraph);
      setRepo.updateMemberCount(iri);
    }
  }
  public static  Set<TTIriRef> getSchemesFromQuery(Query query){
    Set<TTIriRef> schemes = new HashSet<>();
    addSchemesFromQuery(query,schemes);
    return schemes;
  }

  private static  void addSchemesFromQuery(Query query, Set<TTIriRef> schemes) {
    if (query.getIs()!=null) {
      if (query.getIs().getIri() != null) {
        String iri = query.getIs().getIri();
        String scheme=iri.substring(0,iri.lastIndexOf("#")+1);
        schemes.add(iri(scheme));
      }
    }
    for (List<Query> subQueries: Arrays.asList(query.getOr(),query.getAnd(),query.getRule(),query.getWith())){
      if (subQueries!=null)
        for (Query subQuery:subQueries)
          addSchemesFromQuery(subQuery,schemes);
    }
  }

}



