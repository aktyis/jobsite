package org.jobsite.partnerintegration.domain.repository;

import java.time.Instant;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.ExternalJobRef;

/** Hash of the last accepted payload per partner job (package §5.4; not an aggregate). */
public interface ExternalJobReferenceRepository {

  Optional<String> findHash(PartnerId partnerId, ExternalJobRef ref);

  /** Inserts or replaces the hash and {@code lastImportedAt}; keeps {@code firstImportedAt}. */
  void upsert(PartnerId partnerId, ExternalJobRef ref, String payloadHash, Instant importedAt);
}
