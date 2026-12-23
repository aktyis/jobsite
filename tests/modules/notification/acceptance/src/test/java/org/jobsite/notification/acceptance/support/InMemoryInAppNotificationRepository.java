package org.jobsite.notification.acceptance.support;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.repository.InAppNotificationReadRepository;
import org.jobsite.notification.domain.repository.InAppNotificationRepository;

/**
 * In-memory in-app items. {@code insertIfAbsent} is the unique key {@code uq_in_app_source (source
 * event, recipient, type)} (INV-BC15-01): a conflict returns false and changes nothing. The read
 * side is newest first (createdAt desc, id desc) and hides soft-deleted items ({@code
 * ix_in_app_recipient}).
 */
public final class InMemoryInAppNotificationRepository extends MapStore<UUID, InAppNotification>
    implements InAppNotificationRepository, InAppNotificationReadRepository {

  @Override
  public Optional<InAppNotification> findById(InAppNotificationId id) {
    return Optional.ofNullable(rows.get(id.value()));
  }

  @Override
  public boolean insertIfAbsent(InAppNotification item) {
    boolean duplicate =
        rows.values().stream()
            .anyMatch(r ->
                r.sourceEventId().equals(item.sourceEventId())
                    && r.recipientId().equals(item.recipientId())
                    && r.type() == item.type());
    if (duplicate) {
      return false;
    }
    rows.put(item.id().value(), item);
    countSave();
    return true;
  }

  @Override
  public void save(InAppNotification item) {
    rows.put(item.id().value(), item);
    countSave();
  }

  @Override
  public List<InAppNotification> findUnreadByRecipient(UserAccountId recipient) {
    return visible(recipient, true);
  }

  @Override
  public int deleteByRecipient(UserAccountId recipient) {
    List<UUID> ids =
        rows.values().stream()
            .filter(r -> r.recipientId().equals(recipient))
            .map(r -> r.id().value())
            .toList();
    ids.forEach(rows::remove);
    return ids.size();
  }

  @Override
  public List<InAppNotification> page(
      UserAccountId recipient, boolean unreadOnly, int page, int size) {
    return visible(recipient, unreadOnly).stream().skip((long) page * size).limit(size).toList();
  }

  @Override
  public long count(UserAccountId recipient, boolean unreadOnly) {
    return visible(recipient, unreadOnly).size();
  }

  private List<InAppNotification> visible(UserAccountId recipient, boolean unreadOnly) {
    return rows.values().stream()
        .filter(r -> r.recipientId().equals(recipient))
        .filter(r -> r.deletedAt() == null)
        .filter(r -> !unreadOnly || r.readAt() == null)
        .sorted(
            Comparator.comparing(InAppNotification::createdAt)
                .thenComparing(r -> r.id().value())
                .reversed())
        .toList();
  }

  // ---- test access (includes soft-deleted items)

  public List<InAppNotification> allOf(UserAccountId recipient) {
    return rows.values().stream()
        .filter(r -> r.recipientId().equals(recipient))
        .sorted(Comparator.comparing(InAppNotification::createdAt))
        .toList();
  }

  public int size() {
    return rows.size();
  }
}
