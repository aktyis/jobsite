package org.jobsite.partnerintegration.acceptance.support;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.ExternalJobRef;
import org.jobsite.partnerintegration.domain.repository.ExternalJobReferenceRepository;

/**
 * Fake {@link ExternalJobReferenceRepository} (package §5.4, §11 {@code external_job_reference}):
 * key {@code (partnerId, externalJobRef)}; an upsert keeps {@code firstImportedAt} and replaces the
 * hash and {@code lastImportedAt}. Not rolled back by a failed send.
 */
public final class InMemoryExternalJobReferenceRepository
    implements ExternalJobReferenceRepository {

  /** One stored reference. */
  public record Entry(String hash, Instant firstImportedAt, Instant lastImportedAt) {}

  private final Map<String, Entry> entries = new LinkedHashMap<>();

  private static String key(PartnerId partnerId, String ref) {
    return partnerId.value() + "|" + ref;
  }

  @Override
  public synchronized Optional<String> findHash(PartnerId partnerId, ExternalJobRef ref) {
    return Optional.ofNullable(entries.get(key(partnerId, ref.value()))).map(Entry::hash);
  }

  @Override
  public synchronized void upsert(
      PartnerId partnerId, ExternalJobRef ref, String payloadHash, Instant importedAt) {
    String k = key(partnerId, ref.value());
    Entry old = entries.get(k);
    entries.put(
        k, new Entry(payloadHash, old == null ? importedAt : old.firstImportedAt(), importedAt));
  }

  public synchronized boolean contains(PartnerId partnerId, String ref) {
    return entries.containsKey(key(partnerId, ref));
  }

  public synchronized Optional<Entry> entry(PartnerId partnerId, String ref) {
    return Optional.ofNullable(entries.get(key(partnerId, ref)));
  }

  public synchronized long count(PartnerId partnerId) {
    String prefix = partnerId.value() + "|";
    return entries.keySet().stream().filter(k -> k.startsWith(prefix)).count();
  }
}
