package org.jobsite.buildingblocks.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Guard of the kernel migration lane (review KERNEL-W3 S6): {@link ModuleFlywayMigrator} applies
 * every {@code db/kernel/V0_<n>} before any module migration of a fresh schema, so a kernel
 * migration may only name the kernel tables {@code outbox} and {@code inbox} (and its own indexes).
 */
class KernelMigrationScopeTest {

  private static final Set<String> KERNEL_TABLES = Set.of("outbox", "inbox");

  private static final Pattern TABLE_REFERENCE =
      Pattern.compile(
          "\\b(?:table|on|into|update|from|join|references|using)\\s+(?:only\\s+)?"
              + "(?:if\\s+(?:not\\s+)?exists\\s+)?([a-z_][a-z0-9_$.]*)");

  /** {@code db/kernel/*.sql} file name -> table names it references. */
  static Map<String, Set<String>> referencedTables() throws IOException {
    Map<String, Set<String>> tables = new TreeMap<>();
    for (Resource r :
        new PathMatchingResourcePatternResolver().getResources("classpath:db/kernel/*.sql")) {
      String sql =
          r.getContentAsString(StandardCharsets.UTF_8)
              .replaceAll("--[^\\n]*", " ")
              .replaceAll("(?s)/\\*.*?\\*/", " ")
              .replaceAll("'[^']*'", "''")
              .toLowerCase(Locale.ROOT);
      Set<String> names = new TreeSet<>();
      Matcher m = TABLE_REFERENCE.matcher(sql);
      while (m.find()) {
        names.add(m.group(1));
      }
      tables.put(r.getFilename(), names);
    }
    return tables;
  }

  @Test
  @DisplayName("kernel migrations reference only the outbox and inbox tables")
  void onlyKernelTables() throws IOException {
    Map<String, Set<String>> tables = referencedTables();

    assertThat(tables).as("kernel migrations found").containsKeys("V0_1__outbox_inbox.sql");
    assertThat(tables.get("V0_1__outbox_inbox.sql")).containsExactlyInAnyOrder("outbox", "inbox");
    tables.forEach(
        (file, names) -> assertThat(names).as(file).isNotEmpty().isSubsetOf(KERNEL_TABLES));
  }

  @Test
  @DisplayName("the scan detects a reference to another table")
  void scanDetectsOtherTables() {
    Matcher m =
        TABLE_REFERENCE.matcher("create index x on job_posting (id); insert into seeker.cv values");
    Set<String> found = new TreeSet<>();
    while (m.find()) {
      found.add(m.group(1));
    }
    assertThat(found).containsExactly("job_posting", "seeker.cv");
  }
}
