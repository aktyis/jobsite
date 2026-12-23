package org.jobsite.architecture.rules;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.regex.Pattern;

/**
 * The production classes of every project under {@code src/} (Foundations §4: test classes are
 * excluded). Gradle writes to {@code out/<project>/}, which the stock {@code DoNotIncludeTests}
 * patterns do not know, so test output directories are excluded explicitly; the architecture test
 * code itself and the fixtures ({@code org.jobsite.archfixture..}) are excluded by package.
 */
public final class ProductionClasses {

  private static final Pattern TEST_OUTPUT =
      Pattern.compile(
          ".*/(classes/java/(test|integrationTest|testFixtures|pitUnit)|test-classes|out/test)/.*");

  private static JavaClasses cached;

  private ProductionClasses() {}

  public static synchronized JavaClasses get(Scope scope) {
    if (cached == null) {
      JavaClasses all =
          new ClassFileImporter()
              .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
              .withImportOption(location -> !location.matches(TEST_OUTPUT))
              .withImportOption(location -> !location.contains("/out/tests-architecture/"))
              .importPackages(Scope.BASE_PACKAGE);
      cached =
          all.that(
              DescribedPredicate.describe(
                  "are production classes",
                  (JavaClass c) ->
                      scope.excluded().stream()
                          .noneMatch(ex -> Scope.isIn(c.getPackageName(), ex))));
    }
    return cached;
  }
}
