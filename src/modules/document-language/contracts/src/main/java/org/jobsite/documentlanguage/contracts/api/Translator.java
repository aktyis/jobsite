package org.jobsite.documentlanguage.contracts.api;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Arabic/English translation (BC-03 §9.3). When no translation is available the source text is
 * returned with {@code translated = false} (G-XQ-22).
 */
public interface Translator {

  /** Translates the text from {@code source} to {@code target}. */
  Result<TranslatedTextView> translate(String text, Language source, Language target);
}
