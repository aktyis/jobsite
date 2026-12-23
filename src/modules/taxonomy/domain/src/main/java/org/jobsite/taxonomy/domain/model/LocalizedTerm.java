package org.jobsite.taxonomy.domain.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A synonym of a skill in one language (BC-02 §5.1) with its derived {@link #normalizedTerm()}.
 *
 * @param language the language of the term
 * @param term the term as entered (trimmed), 1..200 characters
 */
public record LocalizedTerm(Language language, String term) implements ValueObject {

  /** Maximum length of a term (column {@code skill_synonym.term varchar(200)}). */
  public static final int MAX_LENGTH = 200;

  /** Trims the term; rejects a missing language or a blank / over-long term. */
  public LocalizedTerm {
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(term, "term");
    term = term.strip();
    if (term.isEmpty() || term.length() > MAX_LENGTH || TextRules.hasControl(term)) {
      throw new IllegalArgumentException(
          "term must have 1.." + MAX_LENGTH + " characters and no control characters");
    }
  }

  /** Validated factory; failure {@code TAXONOMY_LABEL_REQUIRED}. */
  public static Result<LocalizedTerm> of(Language language, String term) {
    if (language == null || term == null) {
      return Result.failure(TaxonomyErrors.labelRequired());
    }
    String trimmed = term.strip();
    if (trimmed.isEmpty() || trimmed.length() > MAX_LENGTH || TextRules.hasControl(trimmed)) {
      return Result.failure(TaxonomyErrors.labelRequired());
    }
    return Result.success(new LocalizedTerm(language, trimmed));
  }

  /** The term after the §7 normalization (used for uniqueness and search). */
  public String normalizedTerm() {
    return TermNormalization.normalize(term, language);
  }

  /** Whether this term has the given language and normalized form. */
  public boolean matches(Language otherLanguage, String otherNormalizedTerm) {
    return language == otherLanguage && normalizedTerm().equals(otherNormalizedTerm);
  }

  /** The terms without duplicates of the same (language, normalized term); first one wins. */
  public static Set<LocalizedTerm> distinct(Collection<LocalizedTerm> terms) {
    Map<String, LocalizedTerm> byKey = new LinkedHashMap<>();
    if (terms != null) {
      for (LocalizedTerm t : terms) {
        byKey.putIfAbsent(t.language() + "|" + t.normalizedTerm(), t);
      }
    }
    return Set.copyOf(byKey.values());
  }

  /** Whether both collections hold the same (language, normalized term) pairs. */
  public static boolean sameTerms(Collection<LocalizedTerm> a, Collection<LocalizedTerm> b) {
    return keys(a).equals(keys(b));
  }

  private static Set<String> keys(Collection<LocalizedTerm> terms) {
    Map<String, Boolean> keys = new LinkedHashMap<>();
    if (terms != null) {
      for (LocalizedTerm t : terms) {
        keys.put(t.language() + "|" + t.normalizedTerm(), Boolean.TRUE);
      }
    }
    return keys.keySet();
  }
}
