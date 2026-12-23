package org.jobsite.documentlanguage.application.command;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.model.UploadPolicy;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.ContentTypeDetector;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;
import org.jobsite.documentlanguage.domain.service.StorageKeyFactory;
import org.jobsite.documentlanguage.domain.service.StoredDocumentFactory;

/**
 * StoreDocument (plan S2; INV-BC03-01, -02, -03): early size check, bounded read (at most max + 1
 * bytes), detection from the bytes, sha256, blob put, and only then the metadata row. A failed row
 * write after a successful put deletes the blob best-effort (Q-BC03-PL-05); a failed commit is
 * compensated by the infrastructure (after-rollback hook). A broken upload stream is {@code
 * STORAGE_UNAVAILABLE}, not an exception.
 */
public final class StoreDocumentHandler
    implements CommandHandler<StoreDocument, StoredDocumentView> {

  private static final Logger LOG = System.getLogger(StoreDocumentHandler.class.getName());

  private final StoredDocumentRepository documents;
  private final BlobStorage blobStorage;
  private final ContentTypeDetector contentTypeDetector;
  private final UploadPolicyCatalog uploadPolicies;
  private final Clock clock;
  private final IdGenerator ids;

  public StoreDocumentHandler(
      StoredDocumentRepository documents,
      BlobStorage blobStorage,
      ContentTypeDetector contentTypeDetector,
      UploadPolicyCatalog uploadPolicies,
      Clock clock,
      IdGenerator ids) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.blobStorage = Objects.requireNonNull(blobStorage, "blobStorage");
    this.contentTypeDetector = Objects.requireNonNull(contentTypeDetector, "contentTypeDetector");
    this.uploadPolicies = Objects.requireNonNull(uploadPolicies, "uploadPolicies");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<StoreDocument> commandType() {
    return StoreDocument.class;
  }

  @Override
  public Result<StoredDocumentView> handle(StoreDocument command) {
    StoreDocumentRequest request = command.request();
    DocumentPurpose purpose = DocumentLanguageMapping.toDomain(request.purpose());
    UploadPolicy policy = uploadPolicies.forPurpose(purpose);

    Result<Void> declared = policy.checkSize(request.sizeBytes());
    if (declared.isFailure()) {
      return Result.failure(declared.error());
    }
    byte[] bytes;
    try {
      bytes = readBounded(request.content(), policy.maxSizeBytes() + 1);
    } catch (IOException e) {
      LOG.log(Level.INFO, "upload stream could not be read: {0}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
    if (bytes.length == 0) {
      return Result.failure(DocumentLanguageErrors.emptyFile());
    }
    String detected = contentTypeDetector.detect(new ByteArrayInputStream(bytes));
    Result<Void> check = policy.check(detected, bytes.length);
    if (check.isFailure()) {
      return Result.failure(check.error());
    }
    String contentType = UploadPolicy.baseType(detected);

    OwnerRef owner =
        new OwnerRef(DocumentLanguageMapping.toDomain(request.ownerType()), request.ownerId());
    DocumentId id = DocumentId.newId(ids);
    StorageKey key = StorageKeyFactory.create(owner, id);
    Result<StorageKey> put;
    try {
      put = blobStorage.put(key, new ByteArrayInputStream(bytes), bytes.length, contentType);
    } catch (RuntimeException e) {
      LOG.log(Level.WARNING, "blob put failed for document {0}: {1}", id, e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
    if (put.isFailure()) {
      LOG.log(Level.WARNING, "blob put failed for document {0}: {1}", id, put.error().code());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }

    StoredDocument document =
        StoredDocumentFactory.create(
            id,
            owner,
            purpose,
            request.originalFilename(),
            contentType,
            bytes.length,
            sha256(bytes),
            key,
            clock);
    try {
      documents.save(document);
    } catch (RuntimeException e) {
      compensate(key, id);
      throw e;
    }
    LOG.log(
        Level.DEBUG,
        "document {0} stored: ownerType={1} ownerId={2} purpose={3} size={4}",
        id,
        owner.type(),
        owner.ownerId(),
        purpose,
        bytes.length);
    return Result.success(DocumentLanguageMapping.view(document));
  }

  /** Best effort (Q-BC03-PL-05); logs the real outcome, by document id only. */
  private void compensate(StorageKey key, DocumentId id) {
    if (BlobCalls.delete(blobStorage, key).isSuccess()) {
      LOG.log(Level.WARNING, "metadata write failed; blob of document {0} removed", id);
    } else {
      LOG.log(
          Level.WARNING,
          "metadata write failed; blob delete failed, orphan blob of document {0}",
          id);
    }
  }

  /** Reads at most {@code limit} bytes and closes the stream (INV-BC03-02: bounded streaming). */
  private static byte[] readBounded(InputStream content, long limit) throws IOException {
    try (content) {
      return content.readNBytes(Math.toIntExact(limit));
    }
  }

  private static String sha256(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is required by the JDK", e);
    }
  }
}
