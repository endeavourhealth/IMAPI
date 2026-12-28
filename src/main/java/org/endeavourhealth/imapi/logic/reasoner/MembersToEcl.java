package org.endeavourhealth.imapi.logic.reasoner;

import org.endeavourhealth.imapi.dataaccess.SetRepository;
import org.endeavourhealth.imapi.model.imq.ECLQueryRequest;
import org.endeavourhealth.imapi.model.imq.Entail;
import org.endeavourhealth.imapi.model.imq.Node;
import org.endeavourhealth.imapi.model.imq.Query;
import org.endeavourhealth.imapi.model.tripletree.TTIriRef;
import org.endeavourhealth.imapi.transforms.IMQToECL;
import org.endeavourhealth.imapi.vocabulary.NAMESPACE;

import java.util.*;

public class MembersToEcl {
  private SetRepository setRepository= new SetRepository();

public String getEclFromMembers(String iri) {
  Set<String> descendantsOrSelfOf = setRepository.getDescendantsOrSelfOfFromMembers(iri);
  Set<String> descendantsOf = setRepository.getDescendantsOfFromMembers(iri);
  Set<String> orphans = setRepository.getOrphanMembers(iri);
   StringBuilder ecl= new StringBuilder();;
    int count=0;
    if (!descendantsOrSelfOf.isEmpty()) {
      for (String ancestor : descendantsOrSelfOf) {
        count++;
        ancestor = getEclCode(ancestor);
        if (count > 1) ecl.append("OR ");
        ecl.append("<< ").append(ancestor).append("\n");
      }
    }

    if (!descendantsOf.isEmpty()) {
      for (String ancestor : descendantsOf) {
        count++;
        ancestor = getEclCode(ancestor);
        if (count > 1) ecl.append("OR ");
        ecl.append("< ").append(ancestor).append("\n");
      }
    }
    if (!orphans.isEmpty()) {
      for (String orphan : orphans) {
        String member = getEclCode(orphan);
        count++;
        if (count > 1)
          ecl.append("OR ");
        ecl.append(member).append("\n");
      }
    }
    return ecl.toString();
  }

  private String getEclCode(String iri){
   String namespace= iri.substring(0,iri.lastIndexOf("#")+1);
   if (namespace.equals(NAMESPACE.SNOMED.toString()))
     return iri.substring(iri.lastIndexOf("#")+1);
   else return iri;
  }
  private String getEclFromSubsets(String iri) {
  Set<TTIriRef> subsets= setRepository.getSubsetIrisWithNames(iri);
  if (subsets.isEmpty())
    return "";
  Query query= new Query();
  for (TTIriRef subset:subsets){
    query.addOr(new Query().setIs(new Node().setIri(subset.getIri()).setName(subset.getName()).setEntails(Entail.memberOf)));
  }
    ECLQueryRequest request= new ECLQueryRequest().setQuery(query);
    new IMQToECL().getECLFromQuery(request);
    return request.getEcl();
  }

  private void levelN(Set<String> members,Set<String> inclusionAncestors,Set<String> exclusions) {
  Map<String,Map<String,Set<String>>> levelNParents= setRepository.getLevelNParentInclusions(members);
   setRepository.addNExclusions(members,levelNParents);
    for (String parentIri:levelNParents.keySet()){
      Map<String,Set<String>> InOrOut= levelNParents.get(parentIri);
      if (InOrOut.get("exclusion")==null){
        members.remove(parentIri);
        inclusionAncestors.add(parentIri);
      }
      else if (InOrOut.get("inclusion")!=null){
        int inSize= InOrOut.get("inclusion").size();
        int outSize= InOrOut.get("exclusion").size();
        double ratio = (double) outSize / inSize;
        if (ratio <0.5){
          members.remove(parentIri);
          inclusionAncestors.add(parentIri);
          exclusions.addAll(InOrOut.get("exclusion"));
        }
      }
    }
  }



}
