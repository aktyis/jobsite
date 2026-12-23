package org.jobsite.taxonomy.domain.service;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.taxonomy.domain.model.TermNormalization;

/**
 * BC-02 §7 {@code TermNormalizer} (pure): trim, collapse spaces, lower case; Arabic diacritics and
 * tatweel removed, alef forms, ى and ة unified. Used for synonym uniqueness and search.
 */
public final class TermNormalizer {

  public String normalize(String term, Language language) {
    return TermNormalization.normalize(term, language);
  }
}
