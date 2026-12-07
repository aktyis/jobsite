package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.InputStream;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

/**
 * S3 / MinIO blob storage (package §5.1, Q-BC03-PL-03): private bucket, SSE-S3 requested on every
 * put (INV-BC03-06). The bucket must exist and have default encryption (checked at startup, {@link
 * #verifyBucket()}).
 */
public class S3BlobStorage implements BlobStorage {

  private static final Logger LOG = LoggerFactory.getLogger(S3BlobStorage.class);

  private final S3Client s3;
  private final String bucket;

  public S3BlobStorage(S3Client s3, String bucket) {
    this.s3 = s3;
    this.bucket = bucket;
  }

  /** INV-BC03-06 startup check: the bucket exists and has default server-side encryption. */
  public void verifyBucket() {
    try {
      s3.headBucket(b -> b.bucket(bucket));
      var rules =
          s3.getBucketEncryption(b -> b.bucket(bucket)).serverSideEncryptionConfiguration().rules();
      if (rules.isEmpty()) {
        throw new IllegalStateException("bucket " + bucket + " has no default encryption");
      }
    } catch (SdkException e) {
      throw new IllegalStateException(
          "document bucket " + bucket + " is missing or not encrypted (INV-BC03-06)", e);
    }
  }

  @Override
  public Result<StorageKey> put(
      StorageKey key, InputStream content, long sizeBytes, String contentType) {
    try (content) {
      s3.putObject(
          b ->
              b.bucket(bucket)
                  .key(key.value())
                  .contentType(contentType)
                  .contentLength(sizeBytes)
                  .serverSideEncryption(ServerSideEncryption.AES256),
          RequestBody.fromInputStream(content, sizeBytes));
      return Result.success(key);
    } catch (SdkException | java.io.IOException e) {
      LOG.warn("S3 put failed: {}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }

  @Override
  public Result<InputStream> get(StorageKey key) {
    try {
      return Result.success(s3.getObject(b -> b.bucket(bucket).key(key.value())));
    } catch (NoSuchKeyException e) {
      return Result.failure(
          Error.notFound("DOCUMENT_LANGUAGE_BLOB_MISSING", "The stored file is missing."));
    } catch (SdkException e) {
      LOG.warn("S3 get failed: {}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }

  @Override
  public Result<Void> delete(StorageKey key) {
    try {
      s3.deleteObject(b -> b.bucket(bucket).key(key.value()));
      return Result.success();
    } catch (SdkException e) {
      LOG.warn("S3 delete failed: {}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }
}
