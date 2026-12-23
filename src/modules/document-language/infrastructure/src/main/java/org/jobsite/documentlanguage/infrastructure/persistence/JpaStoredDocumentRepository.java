package org.jobsite.documentlanguage.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.OwnerType;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/**
 * JPA implementation of {@link StoredDocumentRepository}. Writes are flushed at once so that a
 * failed insert surfaces inside the handler (blob compensation, Q-BC03-PL-05). Runs in the bus
 * transaction (K-41).
 */
public class JpaStoredDocumentRepository implements StoredDocumentRepository {

  private final EntityManager em;

  public JpaStoredDocumentRepository(EntityManagerFactory emf) {
    this.em = SharedEntityManagerCreator.createSharedEntityManager(emf);
  }

  @Override
  public void save(StoredDocument document) {
    write(document);
    em.flush();
  }

  @Override
  public void saveAll(Collection<StoredDocument> documents) {
    documents.forEach(this::write);
    em.flush();
  }

  @Override
  public Optional<StoredDocument> findById(DocumentId id) {
    return Optional.ofNullable(em.find(StoredDocumentJpaEntity.class, id.value()))
        .map(JpaStoredDocumentRepository::toDomain);
  }

  @Override
  public List<StoredDocument> findUndeletedByOwner(OwnerRef owner) {
    return byOwner(owner, " and d.deletedAt is null");
  }

  @Override
  public List<StoredDocument> findAllByOwner(OwnerRef owner) {
    return byOwner(owner, "");
  }

  private List<StoredDocument> byOwner(OwnerRef owner, String filter) {
    return em
        .createQuery(
            "select d from DocumentLanguageStoredDocument d"
                + " where d.ownerType = :type and d.ownerId = :owner"
                + filter
                + " order by d.uploadedAt",
            StoredDocumentJpaEntity.class)
        .setParameter("type", owner.type().name())
        .setParameter("owner", owner.ownerId())
        .getResultList()
        .stream()
        .map(JpaStoredDocumentRepository::toDomain)
        .toList();
  }

  private void write(StoredDocument d) {
    StoredDocumentJpaEntity e = em.find(StoredDocumentJpaEntity.class, d.id().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new StoredDocumentJpaEntity(d.id().value());
    }
    e.setOwnerType(d.owner().type().name());
    e.setOwnerId(d.owner().ownerId());
    e.setPurpose(d.purpose().name());
    e.setOriginalFilename(d.originalFilename());
    e.setContentType(d.contentType());
    e.setSizeBytes(d.sizeBytes());
    e.setSha256(d.sha256());
    e.setStorageKey(d.storageKey().value());
    e.setUploadedAt(d.uploadedAt());
    e.setDeletedAt(d.deletedAt());
    if (isNew) {
      em.persist(e);
    }
  }

  static StoredDocument toDomain(StoredDocumentJpaEntity e) {
    return StoredDocument.rehydrate(
        new DocumentId(e.getDocumentId()),
        new OwnerRef(OwnerType.valueOf(e.getOwnerType()), e.getOwnerId()),
        DocumentPurpose.valueOf(e.getPurpose()),
        e.getOriginalFilename(),
        e.getContentType(),
        e.getSizeBytes(),
        e.getSha256(),
        new StorageKey(e.getStorageKey()),
        e.getUploadedAt(),
        e.getDeletedAt());
  }
}
