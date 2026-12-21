package org.endeavourhealth.imapi.logic.reasoner;


import org.eclipse.rdf4j.query.BindingSet;
import org.eclipse.rdf4j.query.TupleQuery;
import org.eclipse.rdf4j.query.TupleQueryResult;
import org.endeavourhealth.imapi.dataaccess.AnthropicSetNamer;
import org.endeavourhealth.imapi.dataaccess.LLMSetNamer;
import org.endeavourhealth.imapi.dataaccess.databases.IMDB;
import org.endeavourhealth.imapi.model.tripletree.TTIriRef;
import org.endeavourhealth.imapi.model.set.QuerySet;
import org.endeavourhealth.imapi.model.set.SetName;


import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.stream.Collectors;


public class SetNamer {

	private static final String DEFAULT_MODEL = "Qwen4-35B-A3B-NVFP4";

	private static final String SYSTEM_PROMPT = """
            You are a clinical terminology specialist who curates value sets / concept sets \
            for health records analytics (SNOMED CT, ICD-10, Read codes, dm+d and similar).

            You will be given the member concepts of one concept set. Give the set a name that \
            a clinician or analyst would immediately recognise as describing what the set is for.

            Naming rules:
            - 2 to 6 words, Title Case, no trailing punctuation.
            - Describe the unifying clinical theme (condition, procedure, drug class, finding, \
            observable, administrative category), not individual members.
            - Prefer standard clinical vocabulary (e.g. "Type 2 Diabetes Mellitus", \
            "Statin Medications", "Lower Limb Amputation") over lay terms.
            - Be as specific as the content allows: if every member is a beta-blocker, say so \
            rather than "Cardiovascular Drugs".
            - If the set mixes themes, name the dominant theme and mention the rest in the description.
            - Do not include the words "Set", "Codes", "Concepts" or "List".
            - The name must differ from every name already assigned to other sets, which are listed \
            for you; if the content is genuinely similar to one of them, add a distinguishing qualifier.

            The description is one or two sentences explaining the scope of the set and anything \
            notable (e.g. "Includes history-of and resolved codes", "Mixed: mostly X with some Y").
            """;

	/** The structured response we ask Claude for. The schema is derived from this record. */

  public List<TTIriRef> exportDuplicateSetNames(Set<String> schemes,Path output) throws IOException {
    Map<String, Set<String>> duplicateNames = getDuplicateSetNames(schemes);
    Map<String,QuerySet> duplicateSetNames= getDuplicateNameMembers(duplicateNames);
    int i=0;
    List<TTIriRef> namedSets = new ArrayList<>();
    for (Map.Entry<String, QuerySet> entry : duplicateSetNames.entrySet()) {
      i++;
      String setId = entry.getKey();
      QuerySet set = entry.getValue();
      List<String> memberNames = new ArrayList<>();
      List<String> usedNames= new ArrayList<>();
      set.members.forEach(m -> memberNames.add(m.getName()));
      try {
        SetName sn = nameSet(setId, memberNames, usedNames);
        namedSets.add(new TTIriRef().setIri(setId).setName(sn.name())
          .setDescription(sn.description()));
        usedNames.add(sn.name());
        System.out.printf("[%d/%d] %s -> %s%n", i, memberNames.size(), setId, sn.name());
      } catch (Exception e) {
        throw new IOException(e.getMessage(), e);
      }
    }
    boolean newFile = !Files.exists(output) || Files.size(output) == 0;
    try (BufferedWriter out = Files.newBufferedWriter(output, StandardCharsets.UTF_8,
      StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
      if (newFile) {
        out.write("set_id,name,description,concept_count");
        out.newLine();
      }
      int q = 0;
      for (Map.Entry<String, QuerySet> entry : duplicateSetNames.entrySet()) {
        q++;
        String setId = entry.getKey();
        QuerySet set = entry.getValue();
        List<String> memberNames = new ArrayList<>();
        set.members.forEach(m -> memberNames.add(m.getName()));
        try {
          TTIriRef namedSet = namedSets.stream()
            .filter(obj -> obj.getIri().equals(setId))
            .findFirst().get();
          out.write(String.join(",", csv(setId), csv(namedSet.getName()), csv(namedSet.getDescription()),
            String.valueOf(memberNames.size())));
          out.newLine();
          out.flush();
          System.out.printf("[%d/%d] %s -> %s%n", i, memberNames.size(), setId, namedSet.getName());
        } catch (Exception e) {
          throw new IOException("Error naming set " + setId + ": " + e.getMessage(), e);
        }
      }
    }
    return namedSets;
  }

	public List<TTIriRef> exportAllUnnamedSets(Path output) throws IOException {
    System.out.println("Getting unnamed sets");
    Map<String, QuerySet> unnamedSets= getUnnamedSets();
    List<TTIriRef> namedSets = new ArrayList<>();
    int i = 0;
    for (Map.Entry<String, QuerySet> entry : unnamedSets.entrySet()) {
      i++;
      String setId = entry.getKey();
      QuerySet set = entry.getValue();
      List<String> memberNames = new ArrayList<>();
      set.members.forEach(m -> memberNames.add(m.getName()));
      try {
        SetName sn = nameSet(setId,  memberNames,null);
        namedSets.add(new TTIriRef().setIri(setId).setName(sn.name())
          .setDescription(sn.description()));
        System.out.printf("[%d/%d] %s -> %s%n", i, memberNames.size(), setId, sn.name());
      } catch (Exception e) {
        throw new IOException(e.getMessage(), e);
      }
    }
    boolean newFile = !Files.exists(output) || Files.size(output) == 0;
    try (BufferedWriter out = Files.newBufferedWriter(output, StandardCharsets.UTF_8,
      StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
      if (newFile) {
        out.write("set_id,name,description,concept_count");
        out.newLine();
      }
      int q = 0;
      for (Map.Entry<String, QuerySet> entry : unnamedSets.entrySet()) {
        q++;
        String setId = entry.getKey();
        QuerySet set = entry.getValue();
        List<String> memberNames = new ArrayList<>();
        set.members.forEach(m -> memberNames.add(m.getName()));
        try {
          TTIriRef namedSet= namedSets.stream()
            .filter(obj -> obj.getIri().equals(setId))
            .findFirst().get();
          out.write(String.join(",", csv(setId), csv(namedSet.getName()), csv(namedSet.getDescription()),
            String.valueOf(memberNames.size())));
          out.newLine();
          out.flush();
          System.out.printf("[%d/%d] %s -> %s%n", i, memberNames.size(), setId, namedSet.getName());
        } catch (Exception e)
        {
          throw new IOException("Error naming set " + setId + ": " + e.getMessage(), e);
        }
      }
    }

      return namedSets;
  }

  static String csv(String s) {
    if (s == null) return "";
    String clean = s.replace("\r", " ").replace("\n", " ");
    return (clean.contains(",") || clean.contains("\""))
      ? "\"" + clean.replace("\"", "\"\"") + "\""
      : clean;
  }


	public static  SetName  nameSet(String setId,List<String> concepts,List<String> usedNames) throws Exception {
		StringBuilder prompt = new StringBuilder();
		prompt.append("Concept set ").append(setId).append(" contains ")
			.append(concepts.size()).append(" concepts:\n");
		for (String c : concepts) {
			prompt.append("- ").append(c).append('\n');
		}
    if (usedNames != null && !usedNames.isEmpty()) {
			usedNames.forEach(n -> prompt.append("- ").append(n).append('\n'));
		}
    String languageService = System.getenv("LLM_LANGUAGE_SERVICE");
    if (languageService.equals("LMSTUDIO")) {
      return LLMSetNamer.generateSetName( setId, prompt.toString());
    }
    else if (languageService.equals("ANTHROPIC")) {
      return AnthropicSetNamer.generateSetName(setId, prompt.toString());
    }
    else
      return null;
	}
  private Map<String,Set<String>>getDuplicateSetNames(Set<String> schemes){
    String spq= """
      			Select distinct ?set ?setName
      			where {
      			Values ?scheme{%s}
      			?set rdf:type im:ConceptSet.
      			?set rdfs:label ?setName.
      			}""".formatted(schemes.stream().map(s -> "<" + s + ">").collect(Collectors.joining(" ")));
   Map<String,Set<String>> duplicateNames = new HashMap<>();
    Map<String,Set<String>> setNames = new HashMap<>();
    try (IMDB conn = IMDB.getConnection()) {
      TupleQuery qry = conn.prepareTupleSparql(spq);
      try (TupleQueryResult rs = qry.evaluate()) {
        while (rs.hasNext()) {
          BindingSet bs = rs.next();
          String iri = bs.getValue("set").stringValue();
          String name = bs.getValue("setName").stringValue();
          setNames.computeIfAbsent(name, setName -> new HashSet<>()).add(iri);
        }
      }
    }
    setNames.forEach((name, iris) -> {
      if (iris.size() > 1) {
        duplicateNames.put(name, iris);
      }
    });
    return duplicateNames;
  }


  private Map<String,QuerySet> getDuplicateNameMembers(Map<String,Set<String>> duplicateNames) throws IOException {
    Map<String,QuerySet> duplicateSetNames= new HashMap<>();
    for (Map.Entry<String,Set<String>> entry: duplicateNames.entrySet()) {
      for (String set : entry.getValue()) {
        String spq = """
          Select distinct ?set ?member ?memberName
          where {
          Values ?set {<%s>}
          ?set rdf:type im:ConceptSet.
          ?set im:hasMember ?member.
          ?member rdfs:label ?memberName.
          }
          """.formatted(set);
        try (IMDB conn = IMDB.getConnection()) {
          TupleQuery qry = conn.prepareTupleSparql(spq);
          try (TupleQueryResult rs = qry.evaluate()) {
            while (rs.hasNext()) {
              BindingSet bs = rs.next();
              String iri = bs.getValue("set").stringValue();
              duplicateSetNames.computeIfAbsent(iri, s -> new QuerySet());
              QuerySet querySet = duplicateSetNames.get(iri);
              querySet.members.add(TTIriRef.iri(bs.getValue("member").stringValue()).setName(bs.getValue("memberName").stringValue()));

            }
          }
        }
      }
    }
    return duplicateSetNames;
  }

	private Map<String,QuerySet> getUnnamedSets() throws IOException {
		String spq = """
			Select distinct ?set ?member ?memberName
			where {
			?set rdf:type im:ConceptSet.
			?set im:hasMember ?member.
			?member rdfs:label ?memberName.
			?set rdfs:label ?setName.
			filter (strstarts(?setName,"Unnamed set"))
			filter exists {
				?query im:uses ?set.
				?query rdf:type im:Query.
			  }
			}
			""";
    Map<String, QuerySet> unnamedSets= new HashMap<>();
		Set<String> usedQueries = new HashSet<>();
		try (IMDB conn = IMDB.getConnection()) {
			TupleQuery qry = conn.prepareTupleSparql(spq);
			try (TupleQueryResult rs = qry.evaluate()) {
				while (rs.hasNext()) {
					BindingSet bs = rs.next();
					String iri = bs.getValue("set").stringValue();
					unnamedSets.computeIfAbsent(iri, set -> new QuerySet());
					QuerySet set = unnamedSets.get(iri);
					set.iri = iri;
					set.name = "Unnamed set...";
					set.members.add(TTIriRef.iri(bs.getValue("member").stringValue()).setName(bs.getValue("memberName").stringValue()));

				}
			}
		}
    return unnamedSets;
	}
}
