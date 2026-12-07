package org.jobsite.documentlanguage.application.command;

import java.io.IOException;
import java.io.InputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/**
 * ExtractText (plan S3; AC-BC03-08): load, ensure readable, read the blob, run the engine. Engine
 * failures and exceptions become {@code EXTRACTION_FAILED} ({@code UNSUPPORTED_FORMAT} passes
 * through); blank text is {@code EXTRACTION_FAILED}. The text is never logged.
 */
public final class ExtractTextHandler implements CommandHandler<ExtractText, ExtractedTextView> {

  private static final Logger LOG = System.getLogger(ExtractTextHandler.class.getName());

  private final StoredDocumentRepository documents;
  private final BlobStorage blobStorage;
  private final TextExtractionEngine textExtractionEngine;

  public ExtractTextHandler(
      StoredDocumentRepository documents,
      BlobStorage blobStorage,
      TextExtractionEngine textExtractionEngine) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.blobStorage = Objects.requireNonNull(blobStorage, "blobStorage");
    this.textExtractionEngine =
        Objects.requireNonNull(textExtractionEngine, "textExtractionEngine");
  }

  @Override
  public Class<ExtractText> commandType() {
    return ExtractText.class;
  }

  @Override
  public Result<ExtractedTextView> handle(ExtractText command) {
    Result<StoredDocument> document =
        documents
            .findById(command.documentId())
            .map(StoredDocument::ensureReadable)
            .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()));
    if (document.isFailure()) {
      return Result.failure(document.error());
    }
    StoredDocument doc = document.value();
    Result<InputStream> blob = BlobCalls.get(blobStorage, doc.storageKey());
    if (blob.isFailure()) {
      return Result.failure(blob.error());
    }
    return extract(doc, blob.value())
        .flatMap(ExtractedText::requireText)
        .map(text -> DocumentLanguageMapping.view(doc.id(), text));
  }

  private Result<ExtractedText> extract(StoredDocument doc, InputStream content) {
    try (content) {
      Result<ExtractedText> r = textExtractionEngine.extract(content, doc.contentType());
      if (r.isSuccess() || DocumentLanguageErrors.UNSUPPORTED_FORMAT.equals(r.error().code())) {
        return r;
      }
      LOG.log(Level.INFO, "extraction failed for document {0}: {1}", doc.id(), r.error().code());
    } catch (IOException | RuntimeException e) {
      LOG.log(
          Level.INFO, "extraction failed for document {0}: {1}", doc.id(), e.getClass().getName());
    }
    return Result.failure(DocumentLanguageErrors.extractionFailed());
  }
}
