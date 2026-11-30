package org.jobsite.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.Map;
import java.util.Set;
import org.jobsite.architecture.rules.Scope;

/** Scopes and class sets of the test-only fixture packages {@code org.jobsite.archfixture..}. */
final class Fixtures {
  static final String ROOT = "org.jobsite.archfixture";
  private static final Map<String, String> SCHEMAS = Map.of("alpha", "alpha", "beta", "beta");

  private Fixtures() {}

  /** Modules that follow every rule (positive control). */
  static Scope good() {
    return new Scope(ROOT + ".good", ROOT + ".kernel", ROOT + ".good.host", Set.of(), SCHEMAS);
  }

  /** Deliberately broken modules, judged against the clean fake kernel. */
  static Scope broken() {
    return new Scope(ROOT + ".broken", ROOT + ".kernel", ROOT + ".broken.host", Set.of(), SCHEMAS);
  }

  /** Deliberately broken kernel (K01, R12), judged with the broken modules. */
  static Scope brokenKernel() {
    return new Scope(
        ROOT + ".broken", ROOT + ".brokenkernel", ROOT + ".broken.host", Set.of(), SCHEMAS);
  }

  static JavaClasses goodClasses() {
    return new ClassFileImporter().importPackages(ROOT + ".kernel", ROOT + ".good");
  }

  static JavaClasses brokenClasses() {
    return new ClassFileImporter()
        .importPackages(ROOT + ".kernel", ROOT + ".broken", ROOT + ".brokenkernel");
  }
}
