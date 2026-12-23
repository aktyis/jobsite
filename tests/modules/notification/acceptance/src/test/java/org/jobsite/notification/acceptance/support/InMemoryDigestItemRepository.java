package org.jobsite.notification.acceptance.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.repository.DigestItemRepository;

/** In-memory digest items; {@code insertIfAbsent} is {@code uq_digest_source}. */
public final class InMemoryDigestItemRepository extends MapStore<UUID, DigestItem>
    implements DigestItemRepository {

  @Override
  public boolean insertIfAbsent(DigestItem item) {
    boolean duplicate =
        rows.values().stream()
            .anyMatch(r ->
                r.sourceEventId().equals(item.sourceEventId())
                    && r.recipientId().equals(item.recipientId())
                    && r.type() == item.type());
    if (duplicate) {
      return false;
    }
    rows.put(item.id(), item);
    countSave();
    return true;
  }

  @Override
  public List<DigestItem> findUndigested(UserAccountId recipient) {
    return rows.values().stream()
        .filter(r -> r.recipientId().equals(recipient) && r.digestedAt() == null)
        .sorted(Comparator.comparing(DigestItem::createdAt).thenComparing(DigestItem::id))
        .toList();
  }

  @Override
  public void saveAll(Collection<DigestItem> items) {
    items.forEach(i -> rows.put(i.id(), i));
    countSave();
  }

  @Override
  public List<UserAccountId> claimPendingRecipients(int limit) {
    return rows.values().stream()
        .filter(r -> r.digestedAt() == null)
        .map(DigestItem::recipientId)
        .distinct()
        .sorted(Comparator.comparing(UserAccountId::toString))
        .limit(limit)
        .toList();
  }

  @Override
  public int deleteByRecipient(UserAccountId recipient) {
    List<UUID> ids =
        rows.values().stream()
            .filter(r -> r.recipientId().equals(recipient))
            .map(DigestItem::id)
            .toList();
    ids.forEach(rows::remove);
    return ids.size();
  }

  // ---- test access

  public List<DigestItem> allOf(UserAccountId recipient) {
    return rows.values().stream()
        .filter(r -> r.recipientId().equals(recipient))
        .sorted(Comparator.comparing(DigestItem::createdAt).thenComparing(DigestItem::id))
        .toList();
  }

  public int size() {
    return rows.size();
  }
}
