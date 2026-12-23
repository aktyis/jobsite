package org.jobsite.documentlanguage.domain.service;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.StorageKey;

/** Deterministic blob key {@code {ownerType}/{ownerId}/{documentId}}; never a file name (§7). */
public final class StorageKeyFactory {

  private StorageKeyFactory() {}

  public static StorageKey create(OwnerRef owner, DocumentId id) {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(id, "id");
    return new StorageKey(owner.type().name() + "/" + owner.ownerId() + "/" + id.value());
  }
}
