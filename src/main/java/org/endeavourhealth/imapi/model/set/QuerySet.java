package org.endeavourhealth.imapi.model.set;

import org.endeavourhealth.imapi.model.tripletree.TTIriRef;

import java.util.ArrayList;
import java.util.List;

public class QuerySet {
	public String iri;
	public String name;
	public List<TTIriRef> members= new ArrayList<>();


}
