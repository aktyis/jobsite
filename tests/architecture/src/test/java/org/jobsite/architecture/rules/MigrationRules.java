package org.jobsite.architecture.rules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Migration rules of Foundations §4 (R22, R23) and §6.4, checked by scanning SQL files below {@code
 * <repo>/src} (not classes).
 *
 * <ul>
 *   <li>R22: module migrations only in {@code
 *       src/modules/<m>/infrastructure/src/main/resources/db/migration/<schema>/V<n>__<desc>.sql}
 *       ({@code n >= 1}, unique per schema); kernel migrations only in {@code
 *       src/building-blocks/infrastructure/src/main/resources/db/kernel/V0_<n>__<desc>.sql}; no
 *       other SQL file in {@code src/**}/src/main.
 *   <li>R23: a module migration contains no schema-qualified identifier other than its own schema,
 *       no {@code REFERENCES <other_schema>.}, no {@code search_path}, no {@code CREATE/ALTER/DROP
 *       SCHEMA}. Kernel migrations contain no schema-qualified identifier at all (§7.4 item 2).
 * </ul>
 */
public final class MigrationRules {

  private static final Pattern MODULE_MIGRATION =
      Pattern.compile(
          "src/modules/([^/]+)/infrastructure/src/main/resources/db/migration/([^/]+)/([^/]+)");
  private static final Pattern KERNEL_MIGRATION =
      Pattern.compile("src/building-blocks/infrastructure/src/main/resources/db/kernel/([^/]+)");
  private static final Pattern MODULE_FILE = Pattern.compile("V([1-9][0-9]*)__[A-Za-z0-9_]+\\.sql");
  private static final Pattern KERNEL_FILE =
      Pattern.compile("V0_([1-9][0-9]*)__[A-Za-z0-9_]+\\.sql");

  private static final String ID = "[a-z_][a-z0-9_$]*";
  private static final Pattern SEARCH_PATH = Pattern.compile("\\bsearch_path\\b");
  private static final Pattern SCHEMA_DDL = Pattern.compile("\\b(create|alter|drop)\\s+schema\\b");
  private static final Pattern REFERENCES =
      Pattern.compile("\\breferences\\s+(" + ID + ")\\s*\\.\\s*(" + ID + ")");
  private static final Pattern QUALIFIED_AFTER_KEYWORD =
      Pattern.compile(
          "\\b(table|into|update|join|from|view|sequence|function|procedure|trigger|type|domain"
              + "|references)\\s+(?:only\\s+)?(?:if\\s+(?:not\\s+)?exists\\s+)?("
              + ID
              + ")\\s*\\.\\s*("
              + ID
              + ")");
  private static final Pattern QUALIFIED_AFTER_ON =
      Pattern.compile(
          "\\bon\\s+(?:only\\s+)?(" + ID + ")\\s*\\.\\s*(" + ID + ")\\s*(?:\\(|using\\b|for\\b)");

  private final Path repoRoot;
  private final Map<String, String> schemaByFolder;

  private MigrationRules(Path repoRoot, Map<String, String> schemaByFolder) {
    this.repoRoot = repoRoot;
    this.schemaByFolder = schemaByFolder;
  }

  /** Modules = folders below {@code <repoRoot>/src/modules}; schema = folder with underscores. */
  public static MigrationRules of(Path repoRoot) {
    Map<String, String> schemas = new HashMap<>();
    Path modules = repoRoot.resolve("src/modules");
    if (Files.isDirectory(modules)) {
      try (Stream<Path> dirs = Files.list(modules)) {
        dirs.filter(Files::isDirectory)
            .map(p -> p.getFileName().toString())
            .forEach(f -> schemas.put(f, f.replace('-', '_')));
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return new MigrationRules(repoRoot, schemas);
  }

  /** Every {@code .sql} file below {@code src/} except test resources, repo-relative. */
  public List<String> sqlFiles() {
    Path src = repoRoot.resolve("src");
    if (!Files.isDirectory(src)) {
      return List.of();
    }
    try (Stream<Path> files = Files.walk(src)) {
      return files
          .filter(Files::isRegularFile)
          .map(p -> repoRoot.relativize(p).toString().replace('\\', '/'))
          .filter(p -> p.toLowerCase(Locale.ROOT).endsWith(".sql"))
          .filter(p -> !p.contains("/src/test/"))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Module migrations found in the right place (used to prove the scan is not empty). */
  public List<String> moduleMigrations() {
    return sqlFiles().stream().filter(p -> MODULE_MIGRATION.matcher(p).matches()).toList();
  }

  /** R22 violations, one message per offending file. */
  public List<String> r22MigrationLocation() {
    List<String> violations = new ArrayList<>();
    Map<String, Set<Integer>> versionsByDir = new HashMap<>();
    for (String path : sqlFiles()) {
      Matcher m = MODULE_MIGRATION.matcher(path);
      Matcher k = KERNEL_MIGRATION.matcher(path);
      if (m.matches()) {
        String folder = m.group(1);
        String dirSchema = m.group(2);
        String file = m.group(3);
        String expected = schemaByFolder.getOrDefault(folder, folder.replace('-', '_'));
        if (!dirSchema.equals(expected)) {
          violations.add(
              path
                  + ": R22 module "
                  + folder
                  + " must put migrations in db/migration/"
                  + expected
                  + "/, not db/migration/"
                  + dirSchema
                  + "/");
        }
        Matcher name = MODULE_FILE.matcher(file);
        if (!name.matches()) {
          violations.add(
              path + ": R22 module migration must be named V<n>__<description>.sql, n >= 1");
        } else if (!versionsByDir
            .computeIfAbsent(folder + "/" + dirSchema, x -> new TreeSet<>())
            .add(Integer.parseInt(name.group(1)))) {
          violations.add(path + ": R22 duplicate migration version V" + name.group(1));
        }
      } else if (k.matches()) {
        Matcher name = KERNEL_FILE.matcher(k.group(1));
        if (!name.matches()) {
          violations.add(path + ": R22 kernel migration must be named V0_<n>__<description>.sql");
        } else if (!versionsByDir
            .computeIfAbsent("kernel", x -> new TreeSet<>())
            .add(Integer.parseInt(name.group(1)))) {
          violations.add(path + ": R22 duplicate kernel migration version V0_" + name.group(1));
        }
      } else {
        violations.add(
            path
                + ": R22 SQL file outside src/modules/<m>/infrastructure/src/main/resources/db/"
                + "migration/<schema>/ and src/building-blocks/infrastructure/src/main/resources/"
                + "db/kernel/");
      }
    }
    return violations;
  }

  /** R23 violations, one message per finding. */
  public List<String> r23NoCrossSchemaReferences() {
    List<String> violations = new ArrayList<>();
    for (String path : sqlFiles()) {
      Optional<String> own;
      Matcher m = MODULE_MIGRATION.matcher(path);
      if (m.matches()) {
        own = Optional.of(schemaByFolder.getOrDefault(m.group(1), m.group(1).replace('-', '_')));
      } else if (KERNEL_MIGRATION.matcher(path).matches()) {
        own = Optional.empty(); // kernel migrations run in every schema: unqualified only
      } else {
        continue; // reported by R22
      }
      violations.addAll(scan(path, read(path), own));
    }
    return violations;
  }

  private String read(String path) {
    try {
      return Files.readString(repoRoot.resolve(path), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Scans one migration; {@code own} empty = kernel migration (no qualifier allowed). */
  List<String> scan(String path, String sql, Optional<String> own) {
    Set<String> found = new LinkedHashSet<>();
    String noComments = SqlText.withoutComments(sql).toLowerCase(Locale.ROOT);
    String code = SqlText.withoutStringLiterals(noComments).replace("\"", "");
    String where = own.map(o -> "schema " + o).orElse("kernel migration");

    if (SEARCH_PATH.matcher(noComments).find()) {
      found.add(path + ": R23 uses search_path (" + where + ")");
    }
    Matcher ddl = SCHEMA_DDL.matcher(code);
    while (ddl.find()) {
      found.add(
          path + ": R23 contains " + ddl.group().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT));
    }
    Matcher fk = REFERENCES.matcher(code);
    while (fk.find()) {
      if (own.isEmpty() || !fk.group(1).equals(own.get())) {
        found.add(
            path
                + ": R23 cross-schema foreign key REFERENCES "
                + fk.group(1)
                + "."
                + fk.group(2)
                + " ("
                + where
                + ")");
      }
    }
    for (Pattern p : List.of(QUALIFIED_AFTER_KEYWORD, QUALIFIED_AFTER_ON)) {
      Matcher q = p.matcher(code);
      while (q.find()) {
        String qualifier = q.group(q.groupCount() - 1);
        String object = q.group(q.groupCount());
        if (own.isEmpty() || !qualifier.equals(own.get())) {
          found.add(
              path
                  + ": R23 schema-qualified identifier "
                  + qualifier
                  + "."
                  + object
                  + " ("
                  + where
                  + ")");
        }
      }
    }
    Set<String> foreign = new TreeSet<>(schemaByFolder.values());
    foreign.add("public");
    own.ifPresent(foreign::remove);
    for (String schema : foreign) {
      Matcher q =
          Pattern.compile("(?<![a-z0-9_$.])" + Pattern.quote(schema) + "\\s*\\.\\s*(" + ID + ")")
              .matcher(code);
      while (q.find()) {
        found.add(
            path
                + ": R23 schema-qualified identifier "
                + schema
                + "."
                + q.group(1)
                + " ("
                + where
                + ")");
      }
    }
    return new ArrayList<>(found);
  }

  /** Minimal SQL lexer: removes comments, blanks single-quoted string literals. */
  static final class SqlText {
    private SqlText() {}

    static String withoutComments(String sql) {
      StringBuilder out = new StringBuilder(sql.length());
      int i = 0;
      boolean inString = false;
      while (i < sql.length()) {
        char c = sql.charAt(i);
        char next = i + 1 < sql.length() ? sql.charAt(i + 1) : '\0';
        if (inString) {
          out.append(c);
          if (c == '\'') {
            inString = false;
          }
          i++;
        } else if (c == '\'') {
          inString = true;
          out.append(c);
          i++;
        } else if (c == '-' && next == '-') {
          while (i < sql.length() && sql.charAt(i) != '\n') {
            i++;
          }
        } else if (c == '/' && next == '*') {
          int end = sql.indexOf("*/", i + 2);
          i = end < 0 ? sql.length() : end + 2;
          out.append(' ');
        } else {
          out.append(c);
          i++;
        }
      }
      return out.toString();
    }

    static String withoutStringLiterals(String sql) {
      return sql.replaceAll("'(?:[^']|'')*'", "''");
    }
  }
}
