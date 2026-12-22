package org.jobsite.cvjobanalysis.integration.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.contracts.api.ExtractionMethod;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;

/**
 * Fake of the BC-03 {@link TextExtractor} contract: text per document, or all calls UNAVAILABLE.
 */
public final class FakeUpstreamTextExtractor implements TextExtractor {

  private final Map<DocumentId, String> texts = new ConcurrentHashMap<>();
  private final AtomicBoolean down = new AtomicBoolean();

  public void put(DocumentId id, String text) {
    texts.put(id, text);
  }

  public void down(boolean value) {
    down.set(value);
  }

  @Override
  public Result<ExtractedTextView> extract(DocumentId id) {
    if (down.get()) {
      return Result.failure(
          Error.unavailable("DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE", "storage is down"));
    }
    String text = texts.get(id);
    if (text == null) {
      return Result.failure(Error.notFound("DOCUMENT_LANGUAGE_DOCUMENT_NOT_FOUND", "no document"));
    }
    return Result.success(new ExtractedTextView(id, text, ExtractionMethod.NATIVE));
  }
}
