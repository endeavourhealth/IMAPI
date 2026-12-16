# Clause Index – Specification

Status: Draft · Source requirements: [`ClauseIndex.md`](ClauseIndex.md)

## 1. Purpose

As a user types into a single text box (e.g. "blood press", "age"), offer ready-made **query clause candidates**. Each candidate combines a health record **type**, a **property** and, optionally, a **concept set** or **concept**. Selecting a candidate returns an IMQ clause the query builder can insert without further lookups.

## 2. Scope

In scope
- An existing dedicated OpenSearch index (the *clause index*) and the job that builds it from the IM graph (GraphDB).
- An autocomplete search, and a fuzzy fallback search, over that index.
- A REST endpoint that returns ranked candidates, each with a generated IMQ clause.

Out of scope
- UI behaviour beyond the contract in §7 (the client debounces input and renders groups).
- Changes to the existing entity index (`OPENSEARCH_INDEX`) or its queries in `IMQToOS`.

## 3. Prequisites

Presence of open search index populated as per InformationManager clause index sender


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

## 4. Source resources (from the open search index)

The open search OPENSEARCH_CLAUSE_INDEX populated with documents conformant to ClauseDocument class

## 5. Technical design

### 5.1 Search queries

New `ClauseQueryBuilder` (`dataaccess`). It reuses the `dataaccess/opensearch` DSL classes (`BoolQuery`, `PrefixQuery`, `MatchQuery`, `Fuzziness`, `SearchSource`) and adds `RankFeatureQuery` and `MultiMatchQuery` where they are missing.

Input normalisation: same as `IMQToOS.buildQuery`. Strip `"{}`, trim, collapse whitespace. Text shorter than 2 characters returns empty.

#### Stage 1 – autocomplete

```json
{
  "size": 30,
  "query": {
    "bool": {
      "filter": [ { "term": { "status": "active" } } ],
      "must": [
        { "bool": {
          "should": [
            { "term":   { "label.keyword": { "value": "referral to pharm", "boost": 10 } } },
            { "prefix": { "keyTerms": { "value": "referraltopharm", "boost": 6, "case_insensitive": true } } },
            { "match":  { "label.prefix": { "query": "referral to pharm", "operator": "and", "boost": 4 } } },
            { "match":  { "terms.prefix": { "query": "referral to pharm", "operator": "and", "boost": 2 } } }
          ],
          "minimum_should_match": 1
        } }
      ],
      "should": [
        { "match": { "label.shingle": { "query": "referral to pharm", "boost": 1 } } },
        { "rank_feature": { "field": "weight", "saturation": { "pivot": 1000 }, "boost": 3 } }
      ]
    }
  },
  "sort": [ { "kindRank": "asc" }, "_score", { "termLength": "asc" } ],
  "track_scores": true,
  "_source": ["kind", "type", "property", "value", "label", "paths","valueType", "memberCount","memberOf"]
}
```

`kindRank` is the first sort key, so every matching PROPERTY comes before any SET, and every SET before any CONCEPT. Within a kind, results are ordered by score, then shorter term. `track_scores` keeps `_score` populated when the sort does not start with it.


### Stage 2 – fuzzy fallback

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
  },
  "sort": [ { "kindRank": "asc" }, "_score", { "termLength": "asc" } ],
  "track_scores": true
}
```

If stage 2 also returns 0 hits, apply a term suggester to `terms` (same approach as `OSQuery.spellingCorrection`) and re-run stage 1 once with the corrected text. The response sets `corrected: "<text>"`.

#### Post-processing (service layer)

1. Remove duplicates by `id`. Merge stage 1 and stage 2 results by `kindRank`, keeping stage 1 hits ahead of stage 2 hits within each kind.
2. **Concept → set expansion (FR-4)**: for each `CONCEPT` hit, add the `SET` docs for its `memberOf` IRIs. Fetch them in one `terms` query on `value.iri`, unless they are already in the results. These sets are flagged `viaConcept: <concept label>`.
3. Group by kind in the order Properties, Sets, Concepts. Keep score order within each group and cap at `size` per group (default 10).

### 5.3 Weighting

| Kind | `weight` |
|------|----------|
| CONCEPT | `usedSetCount` of the concept (0 if absent) |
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
| `baseType` | iri | – | optional, .e.g im:Patient|
| `size` | object {pageNumber, pageSize} | required |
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
| NFR - 5 | The clause uses Entail.descendantOrSelf Of i by default if a concept is selected, Entail.memberOf is a set|


## 9. Code layout

| Component | Package / file |
|-----------|----------------|
| `ClauseDocument`, `ClauseSuggestion`, `ClauseSearchResponse`, `ClauseKind` | `model/search` (Kotlin) |
| `ClauseQueryBuilder` | `dataaccess` |
| `RankFeatureQuery`, `MultiMatchQuery` | `dataaccess/opensearch` |
| `ClauseController` | `controllers` |


## 10. Testing

- **Golden query tests**: add `src/test/resources/opensearch-golden/clause_autocomplete.json`, `clause_fuzzy.json` and `clause_filtered.json`, asserted against `ClauseQueryBuilder` output in the same way as the existing `ngram_*` goldens.
- **Unit**: `ClauseFactory` (one test per kind; asserts `entails` and names), weighting, and dedup/grouping/expansion in `ClauseSearchService` (OpenSearch client mocked with Mockito).
- **Repository**: SPARQL extraction against the test GraphDB fixture. Check that the *Systolic BP* set produces a SET doc bound to `Observation.concept`.
- **Cucumber**: a `clause-search.feature` covering the two worked examples, a misspelling ("blod presure" → fuzzy stage), and the type filter.


