package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * A template version: unique per (key, channel, language). Body non-blank (at most 10 000
 * characters, SMS 480), EMAIL and IN_APP need a subject, placeholders stay inside the allowed set
 * of the key.
 */
public final class NotificationTemplate extends Entity<TemplateId> {

  public static final int MAX_BODY = 10_000;
  public static final int MAX_SMS_BODY = 480;
  public static final int MAX_SUBJECT = 300;

  private final TemplateKey key;
  private final Channel channel;
  private final Language language;
  private String subject;
  private String body;
  private UserAccountId updatedBy;
  private Instant updatedAt;
  private final long version;

  private NotificationTemplate(
      TemplateId id,
      TemplateKey key,
      Channel channel,
      Language language,
      String subject,
      String body,
      UserAccountId updatedBy,
      Instant updatedAt,
      long version) {
    super(id);
    this.key = key;
    this.channel = channel;
    this.language = language;
    this.subject = subject;
    this.body = body;
    this.updatedBy = updatedBy;
    this.updatedAt = updatedAt;
    this.version = version;
  }

  /** A new template; the placeholders must be inside {@code allowedParams}. */
  public static Result<NotificationTemplate> create(
      TemplateId id,
      TemplateKey key,
      Channel channel,
      Language language,
      String subject,
      String body,
      Set<String> allowedParams,
      UserAccountId updatedBy,
      Instant now) {
    Result<Void> valid = validate(channel, subject, body, allowedParams);
    if (valid.isFailure()) {
      return Result.failure(valid.error());
    }
    return Result.success(
        new NotificationTemplate(
            id,
            key,
            channel,
            language,
            normalizeSubject(channel, subject),
            body,
            updatedBy,
            now,
            0));
  }

  /** Rebuilds a stored template. */
  public static NotificationTemplate restore(
      TemplateId id,
      TemplateKey key,
      Channel channel,
      Language language,
      String subject,
      String body,
      UserAccountId updatedBy,
      Instant updatedAt,
      long version) {
    return new NotificationTemplate(
        id, key, channel, language, subject, body, updatedBy, updatedAt, version);
  }

  /** Replaces subject and body when the new text is valid; otherwise nothing changes. */
  public Result<Void> update(
      String newSubject, String newBody, Set<String> allowedParams, UserAccountId by, Instant now) {
    Result<Void> valid = validate(channel, newSubject, newBody, allowedParams);
    if (valid.isFailure()) {
      return valid;
    }
    this.subject = normalizeSubject(channel, newSubject);
    this.body = newBody;
    this.updatedBy = by;
    this.updatedAt = now;
    return Result.success();
  }

  private static String normalizeSubject(Channel channel, String subject) {
    return channel == Channel.SMS ? null : subject;
  }

  private static Result<Void> validate(
      Channel channel, String subject, String body, Set<String> allowedParams) {
    if (body == null || body.isBlank()) {
      return Result.failure(NotificationErrors.bodyRequired());
    }
    boolean needsSubject = channel == Channel.EMAIL || channel == Channel.IN_APP;
    if (needsSubject && (subject == null || subject.isBlank())) {
      return Result.failure(NotificationErrors.subjectRequired());
    }
    int maxBody = channel == Channel.SMS ? MAX_SMS_BODY : MAX_BODY;
    if (body.length() > maxBody) {
      return Result.failure(NotificationErrors.tooLong("body", maxBody));
    }
    if (needsSubject && subject.length() > MAX_SUBJECT) {
      return Result.failure(NotificationErrors.tooLong("subject", MAX_SUBJECT));
    }
    Set<String> used = new LinkedHashSet<>(Placeholders.namesIn(body));
    if (needsSubject) {
      used.addAll(Placeholders.namesIn(subject));
    }
    for (String name : used) {
      if (!allowedParams.contains(name)) {
        return Result.failure(NotificationErrors.invalidPlaceholder(name));
      }
    }
    return Result.success();
  }

  public TemplateKey key() {
    return key;
  }

  public Channel channel() {
    return channel;
  }

  public Language language() {
    return language;
  }

  public String subject() {
    return subject;
  }

  public String body() {
    return body;
  }

  public UserAccountId updatedBy() {
    return updatedBy;
  }

  public Instant updatedAt() {
    return updatedAt;
  }

  public long version() {
    return version;
  }
}
