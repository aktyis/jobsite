package org.jobsite.documentlanguage.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Result of a translation.
 *
 * @param text the text; the source text when {@code translated = false}
 * @param textLanguage language of {@code text}
 * @param requestedTarget requested target language
 * @param translated whether the text was translated
 */
public record TranslatedTextView(
    String text, Language textLanguage, Language requestedTarget, boolean translated) {}
