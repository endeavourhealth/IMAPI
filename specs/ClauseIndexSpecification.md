# Clause Index – Specification

Status: Draft · Source requirements: [`ClauseIndex.md`](ClauseIndex.md)

## 1. Purpose

As a user types into a single text box (e.g. "blood press", "age"), offer ready-made **query clause candidates**. Each candidate combines a health record **type**, a **property** and, optionally, a **concept set** or **concept**. Selecting a candidate returns an IMQ clause the query builder can insert without further lookups.

## 2. Scope

In scope
- A dedicated OpenSearch index (the *clause index*) and the job that builds it from the IM graph (GraphDB).
- An autocomplete search, and a fuzzy fallback search, over that index.
- A REST endpoint that returns ranked candidates, each with a generated IMQ clause.

Out of scope
- UI behaviour beyond the contract in §7 (the client debounces input and renders groups).
- Changes to the existing entity index (`OPENSEARCH_INDEX`) or its queries in `IMQToOS`.

## 3. Functional requirements

| ID | Requirement |
|----|-------------|
| FR-1 | Given free text of ≥ 2 characters, return candidate clause parameters ranked by relevance, then by weighting. |
| FR-2 | A candidate is one of: **(a)** type + property (FR example 2), **(b)** type + property + concept set, **(c)** type + property + concept. |
| FR-3 | Text matches against type, property, set and concept labels and their synonyms (term codes). |
| FR-4 | When text matches a concept, also offer the sets that the concept is a member of (`im:isMemberOf`), each bound to its type + property. This is how "blood press" → *Systolic blood pressure* set → `Observation.concept`. |
| FR-5 | Results are grouped by kind (Properties, Sets, Concepts) in that order. Within each group the most commonly used entries come first, using the weighting in §5.4. |
| FR-6 | Selecting a candidate yields a valid IMQ clause (§6). Sets use `memberOf` entailment; concepts use `descendantsOrSelfOf`. |
| FR-7 | If autocomplete returns fewer than *N* results (default 5), or none, run a fuzzy search and append its new results, without duplicates (§5.3). |
| FR-8 | Optional filters: restrict results to particular record types (e.g. only `Patient`, `Observation`) and/or particular kinds. |
| FR-9 | Inactive entities (status ≠ active) are excluded by default. |

### 3.1 Worked examples

**Example 1 – "blood press"**

| Kind | Label shown | Type | Property | Value |
|------|-------------|------|----------|-------|
| Set | Systolic blood pressure | Observation | concept | set `…#VSET_SystolicBP` |
| Set | Diastolic blood pressure | Observation | concept | set `…#VSET_DiastolicBP` |
| Concept | Systolic arterial pressure | Observation | concept | concept `sn:271649006` |

Selecting the first row produces:

```json
{
  "typeOf": { "iri": "http://endhealth.info/im#Observation", "name": "Observation" },
  "where": {
    "iri": "http://endhealth.info/im#concept",
    "name": "concept",
    "is": [ { "iri": "http://endhealth.info/im#VSET_SystolicBP", "name": "Systolic blood pressure", "entails": "^" } ]
  }
}
```

(`"^"` is the JSON value of `Entail.memberOf`.)

**Example 2 – "age"**

| Kind | Label shown | Type | Property |
|------|-------------|------|----------|
| Property | Age (Patient) | Patient | age |

```json
{
  "typeOf": { "iri": "http://endhealth.info/im#Patient", "name": "Patient" },
  "where": { "iri": "http://endhealth.info/im#age", "name": "age" }
}
```

## 4. Source resources (from the IM graph)

| # | Resource | IM source |
|---|----------|-----------|
| R1 | Concepts (iri, label, synonyms) | `rdfs:label`, `im:hasTermCode/rdfs:label`, `im:status` |
| R2 | Concept sets (iri, label) | entities of type `im:ConceptSet` / `im:ValueSet` |
| R3 | Concept → set membership | `?concept im:isMemberOf ?set` (entailed membership, i.e. after the set is expanded) |
| R4 | Health record types (iri, label) | `sh:NodeShape` data models (`DataModelEntity`), excluding `im:abstract true` |
| R5 | Properties per type, with value type | `?type sh:property ?p . ?p sh:path ?path` with one of `sh:class` (concept range / set), `sh:datatype` (literal), `sh:node` (linked type). Reuse the SPARQL patterns in `DataModelRepository.getPropertySql` and `getPropertyValueSet`. |
| R6 | Set → (type, property) binding | `?set im:binding [ sh:path ?path ; sh:node ?type ]`. This is the same `"path node"` pair already written to `EntityDocument.binding`. |
| R7 | Weighting | `im:usageTotal` on concepts. Derived values for sets/properties are in §5.4. |

## 5. Technical design

### 5.1 Index

- Name taken from env var `OPENSEARCH_CLAUSE_INDEX` (default `clause`). Physical indexes are versioned (`clause_v{yyyyMMddHHmm}`) behind that alias, so a rebuild can swap atomically.
- Uses the same connection settings as today: `OPENSEARCH_URL`, `OPENSEARCH_AUTH`.

#### Document model – `ClauseDocument` (Kotlin, `model/search`)

One document per selectable candidate.

| Field | OS type | Notes |
|-------|---------|-------|
| `id` | keyword | Deterministic: `sha1(kind|type|property|value)`. Rebuilds overwrite the same ids instead of duplicating. |
| `kind` | keyword | `PROPERTY`, `SET`, `CONCEPT` |
| `type` | object `{iri: keyword, name: keyword}` | Health record type |
| `property` | object `{iri, name}` | `sh:path` |
| `value` | object `{iri, name}` | Set or concept. Absent for `PROPERTY`. |
| `valueType` | keyword | Value type IRI: `sh:datatype`, `sh:class` or `sh:node` |
| `label` | text + subfields | The primary display text (see below) |
| `terms` | text + subfields | All synonyms of the matched entity (term codes, preferred name) |
| `keyTerm` | keyword | Normalised prefix keys, built the same way as `EntityDocument.addTermCode`: strip `[ '()\-_./,]`, lowercase, max 30 chars, one per term |
| `memberOf` | keyword[] | (CONCEPT only) Set IRIs, so a concept hit can be expanded to its sets (FR-4) |
| `weight` | rank_feature | Normalised ranking weight (§5.4) |
| `status` | keyword | Used to exclude inactive entries (FR-9) |
| `termLength` | short | Length of the shortest term. Tie-breaker: shorter labels rank higher, matching current `termCode.length` scoring. |

`label` / `terms` sub-fields:
- `.prefix` – edge n-gram analyser (`min_gram 2`, `max_gram 20`, lowercase + asciifolding) at index time, `standard` at search time.
- `.shingle` – standard + shingle (2–3) to reward adjacent word matches ("blood pressure").
- `.keyword` – exact lowercase normaliser, used for exact-match boosting.

#### Mapping (abridged)

```json
{
  "settings": {
    "analysis": {
      "filter": {
        "edge_2_20": { "type": "edge_ngram", "min_gram": 2, "max_gram": 20 },
        "shingle_2_3": { "type": "shingle", "min_shingle_size": 2, "max_shingle_size": 3 }
      },
      "normalizer": { "lc": { "type": "custom", "filter": ["lowercase", "asciifolding"] } },
      "analyzer": {
        "prefix_index": { "tokenizer": "standard", "filter": ["lowercase", "asciifolding", "edge_2_20"] },
        "shingle": { "tokenizer": "standard", "filter": ["lowercase", "asciifolding", "shingle_2_3"] }
      }
    }
  },
  "mappings": {
    "properties": {
      "kind": { "type": "keyword" },
      "type": { "properties": { "iri": { "type": "keyword" }, "name": { "type": "keyword" } } },
      "property": { "properties": { "iri": { "type": "keyword" }, "name": { "type": "keyword" } } },
      "value": { "properties": { "iri": { "type": "keyword" }, "name": { "type": "keyword" } } },
      "valueType": { "type": "keyword" },
      "label": {
        "type": "text", "analyzer": "standard",
        "fields": {
          "prefix": { "type": "text", "analyzer": "prefix_index", "search_analyzer": "standard" },
          "shingle": { "type": "text", "analyzer": "shingle" },
          "keyword": { "type": "keyword", "normalizer": "lc" }
        }
      },
      "terms": { "type": "text", "analyzer": "standard",
        "fields": {
          "prefix": { "type": "text", "analyzer": "prefix_index", "search_analyzer": "standard" },
          "keyword": { "type": "keyword", "normalizer": "lc" }
        }
      },
      "keyTerm": { "type": "keyword" },
      "memberOf": { "type": "keyword" },
      "weight": { "type": "rank_feature" },
      "status": { "type": "keyword" },
      "termLength": { "type": "short" }
    }
  }
}
```

The full mapping is kept as a resource: `src/main/resources/opensearch/clause-index.json`.

### 5.2 Index build

New `ClauseIndexBuilder` (`logic/service`) plus `ClauseIndexRepository` (`dataaccess`, SPARQL only).

1. **Properties**: for each non-abstract data model type and each of its properties (R4, R5), emit a `PROPERTY` doc. Properties inherited from a supertype are emitted once per concrete subtype that can hold them (use `addDataModelSubtypes`). `label` = property name; `terms` = property name + type name.
2. **Sets**: for each set binding (R6), emit a `SET` doc with `label` = set name and `terms` = the set's term codes.
3. **Concepts**: for each active concept that is a member of at least one bound set (R3 ∩ R6), emit one `CONCEPT` doc per distinct (type, property) reached through its sets. Fill `memberOf` with those sets.
4. Compute weights (§5.4).
5. Write to a new physical index through `_bulk` in batches of 5,000. Then point the alias at it in one `_aliases` call and delete the old index. A failed build leaves the alias unchanged.

Triggers:
- Admin endpoint `POST /api/clause/admin/rebuild` (role `IMAdmin`). Runs asynchronously and returns a job id.
- Optionally after a full IM load, in the same place the entity index is refreshed.
- Incremental: when `FilerService` files a set, data model or binding, re-index the affected docs (delete by `value.iri` / `type.iri`, then re-insert). Phase 2.

### 5.3 Search queries

New `ClauseQueryBuilder` (`dataaccess`). It reuses the `dataaccess/opensearch` DSL classes (`BoolQuery`, `PrefixQuery`, `MatchQuery`, `Fuzziness`, `SearchSource`) and adds `RankFeatureQuery` and `MultiMatchQuery` where they are missing.

Input normalisation: same as `IMQToOS.buildQuery`. Strip `"{}`, trim, collapse whitespace. Text shorter than 2 characters returns empty.

#### Stage 1 – autocomplete

```json
{
  "size": 30,
  "query": {
    "bool": {
      "filter": [ { "term": { "status": "active" } } ],
      "should": [
        { "term":   { "label.keyword": { "value": "<text>", "boost": 10 } } },
        { "prefix": { "keyTerm": { "value": "<normalisedText>", "boost": 6, "case_insensitive": true } } },
        { "match":  { "label.prefix": { "query": "<text>", "operator": "and", "boost": 4 } } },
        { "match":  { "terms.prefix": { "query": "<text>", "operator": "and", "boost": 2 } } },
        { "match":  { "label.shingle": { "query": "<text>", "boost": 1 } } },
        { "rank_feature": { "field": "weight", "saturation": { "pivot": 1000 }, "boost": 3 } }
      ],
      "minimum_should_match": 1
    }
  },
  "sort": [ "_score", { "termLength": "asc" } ],
  "_source": ["kind", "type", "property", "value", "label", "valueType", "memberOf"]
}
```

`minimum_should_match: 1` is applied to the text clauses only. In the implementation, wrap the four text clauses in a nested `bool` so that `rank_feature` alone cannot produce a hit.

Optional filters (FR-8) add `terms` filters on `type.iri` and `kind`.

#### Stage 2 – fuzzy fallback

Run only when stage 1 returns fewer than `minResults` (default 5) hits.

```json
{
  "size": 30,
  "query": {
    "bool": {
      "filter": [ { "term": { "status": "active" } } ],
      "must": {
        "multi_match": {
          "query": "<text>",
          "fields": ["label^3", "terms"],
          "fuzziness": "AUTO",
          "prefix_length": 1,
          "operator": "and"
        }
      },
      "should": [ { "rank_feature": { "field": "weight", "saturation": { "pivot": 1000 } } } ]
    }
  }
}
```

If stage 2 also returns 0 hits, apply a term suggester to `terms` (same approach as `OSQuery.spellingCorrection`) and re-run stage 1 once with the corrected text. The response sets `corrected: "<text>"`.

#### Post-processing (service layer)

1. Remove duplicates by `id`. Stage 1 results stay ahead of stage 2 results.
2. **Concept → set expansion (FR-4)**: for each `CONCEPT` hit, add the `SET` docs for its `memberOf` IRIs. Fetch them in one `terms` query on `value.iri`, unless they are already in the results. These sets are flagged `viaConcept: <concept label>`.
3. Group by kind in the order Properties, Sets, Concepts. Keep score order within each group and cap at `size` per group (default 10).

### 5.4 Weighting

| Kind | `weight` |
|------|----------|
| CONCEPT | `im:usageTotal` of the concept (0 if absent) |
| SET | `max(usageTotal of members)` + `count(queries that reference the set)` × 100 |
| PROPERTY | `count(queries in IM that use the type+property)` × 100. A data model property with no usage gets a floor of 1. |

Values are stored as-is. Saturation in `rank_feature` normalises them, so large counts cannot drown out text relevance. The pivot is configurable (`clause.weight.pivot`).

## 6. Clause generation

`ClauseFactory.toClause(ClauseDocument): Query`

| Kind | Output |
|------|--------|
| PROPERTY | `Query.typeOf = Node(type)`; `where = Where(iri=property)`. Value constraints are left for the user (e.g. an age range). |
| SET | as above, with `where.is = [Node(iri=set, entails=Entail.memberOf)]` |
| CONCEPT | as above, with `where.is = [Node(iri=concept, entails=Entail.descendantsOrSelfOf)]` |

Names are populated on all IRIs so the query display does not need a second lookup. The clause is serialised with the existing IMQ Jackson configuration.

## 7. API

`GET /api/clause/public/search`

| Param | Type | Default | Notes |
|-------|------|---------|-------|
| `term` | string | – | required, ≥ 2 chars |
| `types` | iri[] | – | FR-8 |
| `kinds` | enum[] | all | `PROPERTY,SET,CONCEPT` |
| `size` | int | 10 | per group, max 50 |
| `minResults` | int | 5 | threshold for the fuzzy stage |

Response `ClauseSearchResponse`:

```json
{
  "term": "blood press",
  "corrected": null,
  "groups": [
    { "kind": "SET", "items": [
      { "id": "…", "label": "Systolic blood pressure",
        "type": { "iri": "…#Observation", "name": "Observation" },
        "property": { "iri": "…#concept", "name": "concept" },
        "value": { "iri": "…#VSET_SystolicBP", "name": "Systolic blood pressure" },
        "viaConcept": null, "score": 12.4, "stage": "autocomplete",
        "clause": { "typeOf": { … }, "where": { … } } } ] }
  ]
}
```

`POST /api/clause/admin/rebuild` → `202 { "jobId": "…" }`; `GET /api/clause/admin/rebuild/{jobId}` → status and counts per kind.

Generated TypeScript models for `ClauseDocument`, `ClauseSearchResponse` and `ClauseSuggestion` are produced with `./gradlew generateTypeScript`.

## 8. Non-functional requirements

| ID | Requirement |
|----|-------------|
| NFR-1 | p95 latency ≤ 150 ms for stage 1 and ≤ 300 ms including stage 2, measured at the API |
| NFR-2 | The full rebuild completes in ≤ 15 min on the production IM, without search downtime (alias swap) |
| NFR-3 | No new env vars except `OPENSEARCH_CLAUSE_INDEX`. A missing index returns an empty result and logs a warning; it does not return a 500. |
| NFR-4 | The search endpoint uses the same auth and public/protected conventions as the existing search controllers |

## 9. Code layout

| Component | Package / file |
|-----------|----------------|
| `ClauseDocument`, `ClauseSuggestion`, `ClauseSearchResponse`, `ClauseKind` | `model/search` (Kotlin) |
| `ClauseIndexRepository` (SPARQL extraction) | `dataaccess` (Kotlin) |
| `ClauseQueryBuilder` | `dataaccess` |
| `RankFeatureQuery`, `MultiMatchQuery` | `dataaccess/opensearch` |
| `ClauseIndexBuilder`, `ClauseSearchService`, `ClauseFactory` | `logic/service` |
| `ClauseController` | `controllers` |
| Index mapping | `src/main/resources/opensearch/clause-index.json` |

## 10. Testing

- **Golden query tests**: add `src/test/resources/opensearch-golden/clause_autocomplete.json`, `clause_fuzzy.json` and `clause_filtered.json`, asserted against `ClauseQueryBuilder` output in the same way as the existing `ngram_*` goldens.
- **Unit**: `ClauseFactory` (one test per kind; asserts `entails` and names), weighting, and dedup/grouping/expansion in `ClauseSearchService` (OpenSearch client mocked with Mockito).
- **Repository**: SPARQL extraction against the test GraphDB fixture. Check that the *Systolic BP* set produces a SET doc bound to `Observation.concept`.
- **Cucumber**: a `clause-search.feature` covering the two worked examples, a misspelling ("blod presure" → fuzzy stage), and the type filter.

## 11. Delivery phases

1. Model, mapping, full rebuild, stage 1 search, endpoint, golden tests.
2. Stage 2 fuzzy search, spelling correction, concept → set expansion.
3. Incremental indexing from `FilerService`, and query-usage weighting for sets and properties.

## 12. Open questions

1. Should concepts with no bound set be offered when a property's `sh:class` range subsumes them (via `isA`)? This would widen coverage but inflate the index. The proposal leaves it out of phase 1.
2. Should "common" sets be curated (e.g. a flag on the set) in addition to usage weighting?
3. Is `descendantsOrSelfOf` the right default entailment for a single selected concept, or should it be `equal`?
4. Should the index include the type's own label as a candidate (type-only clause, e.g. "Observation"), or is property the minimum?
