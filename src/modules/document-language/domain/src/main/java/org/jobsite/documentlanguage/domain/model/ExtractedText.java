package org.jobsite.documentlanguage.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Raw text taken from a document (package §5.3). Never logged (INV-BC03-08).
 *
 * @param text the text (may be empty as returned by an engine)
 * @param method native extraction or OCR
 */
public record ExtractedText(String text, ExtractionMethod method) implements ValueObject {

  public ExtractedText {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(method, "method");
  }

  /**
   * This text if it holds any non-blank character; otherwise {@code EXTRACTION_FAILED} (package
   * §5.3: empty OCR text; AC-BC03-08: no text could be obtained).
   */
  public Result<ExtractedText> requireText() {
    return text.isBlank()
        ? Result.failure(DocumentLanguageErrors.extractionFailed())
        : Result.success(this);
  }

  /** Hides the text, so a stray {@code toString} in a log cannot leak it (INV-BC03-08). */
  @Override
  public String toString() {
    return "ExtractedText[method=" + method + ", length=" + text.length() + "]";
  }
}
