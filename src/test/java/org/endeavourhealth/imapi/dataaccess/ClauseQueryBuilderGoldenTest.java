package org.endeavourhealth.imapi.dataaccess;

import com.fasterxml.jackson.databind.JsonNode;
import org.endeavourhealth.imapi.model.search.ClauseKind;
import org.endeavourhealth.imapi.utility.SharedObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Compares the clause index requests built by {@link ClauseQueryBuilder} with golden files in
 * src/test/resources/opensearch-golden. A missing golden file is written and the test fails once so it is reviewed.
 * The comparison is exact (sort order is significant here).
 */
class ClauseQueryBuilderGoldenTest {
  private static final Path GOLDEN_DIR = Path.of("src/test/resources/opensearch-golden");

  private static Map<String, Supplier<String>> cases() {
    ClauseQueryBuilder builder = new ClauseQueryBuilder();
    Map<String, Supplier<String>> cases = new LinkedHashMap<>();
    cases.put("clause_autocomplete", () -> builder.autocomplete("referral to pharm", null).toString());
    cases.put("clause_fuzzy", () -> builder.fuzzy("blod presure", null).toString());
    cases.put("clause_filtered", () -> builder.autocomplete("blood press", EnumSet.of(ClauseKind.SET, ClauseKind.CONCEPT)).toString());
    return cases;
  }

  @Test
  void queriesMatchTheGoldenFiles() throws Exception {
    List<String> created = new ArrayList<>();
    List<String> differences = new ArrayList<>();
    Files.createDirectories(GOLDEN_DIR);
    for (Map.Entry<String, Supplier<String>> entry : cases().entrySet()) {
      JsonNode actual = SharedObjectMapper.INSTANCE.readTree(entry.getValue().get());
      Path golden = GOLDEN_DIR.resolve(entry.getKey() + ".json");
      if (!Files.exists(golden)) {
        Files.writeString(golden, SharedObjectMapper.INSTANCE.writerWithDefaultPrettyPrinter().writeValueAsString(actual) + "\n");
        created.add(entry.getKey());
      } else {
        JsonNode expected = SharedObjectMapper.INSTANCE.readTree(Files.readString(golden));
        if (!expected.equals(actual)) differences.add(entry.getKey() + "\n  expected: " + expected + "\n  actual:   " + actual);
      }
    }
    if (!created.isEmpty()) fail("Created golden files for " + created + ". Review, commit them and run the test again.");
    assertThat(differences).as("queries that differ from their golden files").isEmpty();
  }

  @Test
  void normaliseStripsAndRejectsShortText() {
    assertThat(ClauseQueryBuilder.normalise("  \"blood   {press}\" ")).isEqualTo("blood press");
    assertThat(ClauseQueryBuilder.normalise(" a ")).isNull();
    assertThat(ClauseQueryBuilder.normalise(null)).isNull();
  }
}
