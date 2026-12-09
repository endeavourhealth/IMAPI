package org.endeavourhealth.imapi.model.set;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

public record SetName(
	@JsonPropertyDescription("Concise, meaningful name for the concept set (2-10 words, Title Case)")
	String name,
	@JsonPropertyDescription("One or two sentences describing the scope of the set")
	String description) {}
