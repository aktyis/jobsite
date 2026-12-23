package org.jobsite.documentlanguage.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Location of a blob in the blob storage (package §5.2), {@code
 * "{ownerType}/{ownerId}/{documentId}"}.
 *
 * @param value the key; never blank
 */
public record StorageKey(String value) implements ValueObject {

  public StorageKey {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("storage key must not be blank");
    }
  }
}
