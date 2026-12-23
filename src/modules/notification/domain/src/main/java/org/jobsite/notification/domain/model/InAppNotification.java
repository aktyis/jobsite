package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** An item of the user's notification center. Only the recipient may act on it. */
public final class InAppNotification extends Entity<InAppNotificationId> {

  private final UserAccountId recipientId;
  private final NotificationType type;
  private final NotificationCategory category;
  private final Map<String, String> params;
  private final String actionPath;
  private final UUID sourceEventId;
  private final Instant createdAt;
  private Instant readAt;
  private Instant deletedAt;
  private final long version;

  private InAppNotification(
      InAppNotificationId id,
      UserAccountId recipientId,
      NotificationType type,
      NotificationCategory category,
      Map<String, String> params,
      String actionPath,
      UUID sourceEventId,
      Instant createdAt,
      Instant readAt,
      Instant deletedAt,
      long version) {
    super(id);
    this.recipientId = Objects.requireNonNull(recipientId, "recipientId");
    this.type = Objects.requireNonNull(type, "type");
    this.category = Objects.requireNonNull(category, "category");
    this.params = Map.copyOf(params);
    this.actionPath = actionPath;
    this.sourceEventId = Objects.requireNonNull(sourceEventId, "sourceEventId");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.readAt = readAt;
    this.deletedAt = deletedAt;
    this.version = version;
  }

  /** A new, unread item. */
  public static InAppNotification create(
      InAppNotificationId id,
      UserAccountId recipientId,
      NotificationType type,
      NotificationCategory category,
      Map<String, String> params,
      String actionPath,
      UUID sourceEventId,
      Instant now) {
    return new InAppNotification(
        id, recipientId, type, category, params, actionPath, sourceEventId, now, null, null, 0);
  }

  /** Rebuilds a stored item. */
  public static InAppNotification restore(
      InAppNotificationId id,
      UserAccountId recipientId,
      NotificationType type,
      NotificationCategory category,
      Map<String, String> params,
      String actionPath,
      UUID sourceEventId,
      Instant createdAt,
      Instant readAt,
      Instant deletedAt,
      long version) {
    return new InAppNotification(
        id,
        recipientId,
        type,
        category,
        params,
        actionPath,
        sourceEventId,
        createdAt,
        readAt,
        deletedAt,
        version);
  }

  /** Marks the item read (the first time stays); another user or a deleted item is NOT_FOUND. */
  public Result<Void> markRead(UserAccountId actor, Instant now) {
    if (!visibleTo(actor)) {
      return Result.failure(NotificationErrors.notFound());
    }
    if (readAt == null) {
      readAt = now;
    }
    return Result.success();
  }

  /** Soft delete. */
  public Result<Void> delete(UserAccountId actor, Instant now) {
    if (!visibleTo(actor)) {
      return Result.failure(NotificationErrors.notFound());
    }
    deletedAt = now;
    return Result.success();
  }

  private boolean visibleTo(UserAccountId actor) {
    return recipientId.equals(actor) && deletedAt == null;
  }

  public UserAccountId recipientId() {
    return recipientId;
  }

  public NotificationType type() {
    return type;
  }

  public NotificationCategory category() {
    return category;
  }

  public Map<String, String> params() {
    return params;
  }

  public String actionPath() {
    return actionPath;
  }

  public UUID sourceEventId() {
    return sourceEventId;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant readAt() {
    return readAt;
  }

  public Instant deletedAt() {
    return deletedAt;
  }

  public long version() {
    return version;
  }
}
