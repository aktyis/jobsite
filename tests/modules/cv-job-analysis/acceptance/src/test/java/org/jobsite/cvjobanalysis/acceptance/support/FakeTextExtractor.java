package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.cvjobanalysis.domain.port.ExtractedText;
import org.jobsite.cvjobanalysis.domain.port.TextExtractor;

/** Port fake: text per document, or a programmed failure. Unknown documents give plain text. */
public final class FakeTextExtractor implements TextExtractor {

  public static final String DEFAULT_TEXT = "default cv text";

  private final Map<DocumentId, Result<ExtractedText>> answers = new HashMap<>();
  private int calls;

  public FakeTextExtractor text(DocumentId doc, String text) {
    answers.put(doc, Result.success(new ExtractedText(text, null)));
    return this;
  }

  /** The BC-03 storage is down: retryable. */
  public FakeTextExtractor unavailable(DocumentId doc) {
    answers.put(
        doc,
        Result.failure(
            Error.unavailable("DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE", "storage is down")));
    return this;
  }

  /** BC-03 refuses the format: a business failure, never retried. */
  public FakeTextExtractor unsupported(DocumentId doc) {
    answers.put(
        doc,
        Result.failure(
            Error.validation("DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT", "format not supported")));
    return this;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Result<ExtractedText> extract(DocumentId documentId) {
    calls++;
    return answers.getOrDefault(documentId, Result.success(new ExtractedText(DEFAULT_TEXT, null)));
  }
}
