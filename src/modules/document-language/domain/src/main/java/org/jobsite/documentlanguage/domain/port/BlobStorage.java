package org.jobsite.documentlanguage.domain.port;

import java.io.InputStream;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.StorageKey;

/** Outbound ACL to the object store (package §5.1). */
public interface BlobStorage {

  /** Stores the bytes (encrypted at rest, INV-BC03-06). */
  Result<StorageKey> put(StorageKey key, InputStream content, long sizeBytes, String contentType);

  Result<InputStream> get(StorageKey key);

  /** Idempotent: a missing key is a success. */
  Result<Void> delete(StorageKey key);
}
