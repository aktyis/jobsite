package org.jobsite.documentlanguage.acceptance.support;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/**
 * In-memory {@link StoredDocumentRepository} (Foundations §10.3). Like the table, it holds one
 * entry per {@code DocumentId}; it is not rolled back by a failed send (assert on results/events).
 */
public final class InMemoryStoredDocumentRepository implements StoredDocumentRepository {

  private final Map<DocumentId, StoredDocument> rows = new LinkedHashMap<>();

  @Override
  public synchronized void save(StoredDocument document) {
    rows.put(document.id(), document);
  }

  @Override
  public synchronized void saveAll(Collection<StoredDocument> documents) {
    documents.forEach(this::save);
  }

  @Override
  public synchronized Optional<StoredDocument> findById(DocumentId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public synchronized List<StoredDocument> findUndeletedByOwner(OwnerRef owner) {
    List<StoredDocument> result = new ArrayList<>();
    for (StoredDocument d : rows.values()) {
      if (d.deletedAt() == null
          && d.owner().type() == owner.type()
          && d.owner().ownerId().equals(owner.ownerId())) {
        result.add(d);
      }
    }
    return result;
  }

  /** Every row ever saved, deleted ones included (test read-back). */
  public synchronized List<StoredDocument> all() {
    return List.copyOf(rows.values());
  }

  public synchronized int size() {
    return rows.size();
  }
}
