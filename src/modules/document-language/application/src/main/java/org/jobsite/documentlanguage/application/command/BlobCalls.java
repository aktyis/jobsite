package org.jobsite.documentlanguage.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.BlobStorage;

/** Blob calls whose adapter failures (results or exceptions) become STORAGE_UNAVAILABLE. */
public final class BlobCalls {

  private BlobCalls() {}

  public static Result<Void> delete(BlobStorage storage, StorageKey key) {
    try {
      Result<Void> r = storage.delete(key);
      return r.isSuccess() ? r : Result.failure(DocumentLanguageErrors.storageUnavailable());
    } catch (RuntimeException e) {
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }

  public static Result<InputStream> get(BlobStorage storage, StorageKey key) {
    try {
      Result<InputStream> r = storage.get(key);
      return r.isSuccess() ? r : Result.failure(DocumentLanguageErrors.storageUnavailable());
    } catch (RuntimeException e) {
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }
}
