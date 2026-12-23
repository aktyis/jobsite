package org.jobsite.documentlanguage.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.StoredDocument;

/** Persistence of {@link StoredDocument} (table {@code document}). */
public interface StoredDocumentRepository {

  void save(StoredDocument document);

  void saveAll(Collection<StoredDocument> documents);

  /** Deleted rows included. */
  Optional<StoredDocument> findById(DocumentId id);

  List<StoredDocument> findUndeletedByOwner(OwnerRef owner);

  /**
   * Every document of the owner, soft-deleted ones included (purge, INV-BC03-07, P3-BC03-B2). The
   * default serves implementations that never keep deleted rows; the JPA repository overrides it.
   */
  default List<StoredDocument> findAllByOwner(OwnerRef owner) {
    return findUndeletedByOwner(owner);
  }
}
