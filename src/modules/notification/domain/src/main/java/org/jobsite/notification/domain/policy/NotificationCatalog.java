package org.jobsite.notification.domain.policy;

import static org.jobsite.notification.domain.model.NotificationCategory.ACCOUNT;
import static org.jobsite.notification.domain.model.NotificationCategory.APPLICATION;
import static org.jobsite.notification.domain.model.NotificationCategory.JOB;
import static org.jobsite.notification.domain.model.NotificationCategory.MATCH;
import static org.jobsite.notification.domain.model.NotificationCategory.MODERATION;
import static org.jobsite.notification.domain.model.NotificationCategory.PROFILE;
import static org.jobsite.notification.domain.model.NotificationCategory.SECURITY;
import static org.jobsite.notification.domain.model.NotificationCategory.VERIFICATION;
import static org.jobsite.notification.domain.model.NotificationType.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.notification.domain.model.NotificationCategory;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.TemplateKey;

/** The fixed catalog: one row per notification type (package section 5.4). */
public final class NotificationCatalog {

  /** Who receives a type. */
  public enum Audience {
    SEEKER,
    USER,
    EMPLOYER,
    JOB_OWNER
  }

  /** One catalog row; {@code params} are the placeholders the template of the key may use. */
  public record Entry(
      NotificationType type,
      TemplateKey templateKey,
      NotificationCategory category,
      String actionPath,
      Audience audience,
      List<String> params) {}

  private static final Map<NotificationType, Entry> ROWS = new EnumMap<>(NotificationType.class);

  private static void add(
      NotificationType type,
      String key,
      NotificationCategory category,
      String path,
      Audience audience,
      String... params) {
    ROWS.put(
        type, new Entry(type, new TemplateKey(key), category, path, audience, List.of(params)));
  }

  static {
    add(SEEKER_WELCOME, "seeker-welcome", ACCOUNT, "/profile", Audience.SEEKER);
    add(ONBOARDING_NUDGE, "onboarding-next-level", PROFILE, "/profile", Audience.SEEKER, "level");
    add(
        ACCOUNT_DELETION_CONFIRMATION,
        "account-deletion-requested",
        ACCOUNT,
        null,
        Audience.SEEKER);
    add(SEEKER_DEACTIVATED, "seeker-deactivated", ACCOUNT, null, Audience.SEEKER, "byAdmin");
    add(SEEKER_REACTIVATED, "seeker-reactivated", ACCOUNT, "/profile", Audience.SEEKER, "byAdmin");
    add(
        CV_REVIEW_REQUESTED,
        "cv-review-requested",
        PROFILE,
        "/profile/cv-review",
        Audience.SEEKER,
        "needsReviewCount");
    add(CV_PARSING_FAILED, "cv-parsing-failed", PROFILE, "/profile", Audience.SEEKER);
    add(
        NEW_MATCH,
        "new-match",
        MATCH,
        "/jobs/{jobPostingId}",
        Audience.SEEKER,
        "jobTitle",
        "matchScore");
    add(
        SHORTLIST_READY,
        "shortlist-ready",
        MATCH,
        "/employer/jobs/{jobPostingId}/shortlist",
        Audience.EMPLOYER,
        "candidateCount",
        "jobTitle");
    add(
        WEEKLY_RECOMMENDATIONS,
        "weekly-recommendations",
        MATCH,
        "/recommendations",
        Audience.SEEKER,
        "count");
    add(EMPLOYER_WELCOME, "employer-welcome", ACCOUNT, "/employer", Audience.EMPLOYER);
    add(EMPLOYER_VERIFIED, "employer-verified", VERIFICATION, "/employer", Audience.EMPLOYER);
    add(
        EMPLOYER_VERIFICATION_PENDING,
        "employer-verification-manual-review",
        VERIFICATION,
        "/employer/verification",
        Audience.EMPLOYER);
    add(
        EMPLOYER_VERIFICATION_REJECTED,
        "employer-verification-rejected",
        VERIFICATION,
        "/employer/verification",
        Audience.EMPLOYER,
        "reason");
    add(
        EMPLOYER_VERIFICATION_REVOKED,
        "employer-verification-revoked",
        VERIFICATION,
        "/employer/verification",
        Audience.EMPLOYER,
        "reason");
    add(EMPLOYER_DEACTIVATED, "employer-deactivated", ACCOUNT, null, Audience.EMPLOYER, "reason");
    add(EMPLOYER_REACTIVATED, "employer-reactivated", ACCOUNT, "/employer/jobs", Audience.EMPLOYER);
    add(
        JOB_EXPIRED_RENEWAL_OFFER,
        "job-expired-renewal",
        JOB,
        "/employer/jobs/{jobPostingId}",
        Audience.JOB_OWNER,
        "jobTitle");
    add(
        JOB_SUSPENDED,
        "job-suspended",
        MODERATION,
        "/employer/jobs/{jobPostingId}",
        Audience.JOB_OWNER,
        "reason");
    add(
        SAVED_SEARCH_ALERT,
        "saved-search-alert",
        JOB,
        "/jobs/{jobPostingId}",
        Audience.SEEKER,
        "jobTitle");
    add(
        APPLICATION_CONFIRMATION,
        "application-confirmation",
        APPLICATION,
        "/applications/{applicationId}",
        Audience.SEEKER,
        "jobTitle");
    add(
        NEW_APPLICATION,
        "new-application",
        APPLICATION,
        "/employer/applications/{applicationId}",
        Audience.EMPLOYER,
        "jobTitle");
    add(
        APPLICATION_STATUS_CHANGED,
        "application-status-changed",
        APPLICATION,
        "/applications/{applicationId}",
        Audience.SEEKER,
        "oldStatus",
        "newStatus",
        "jobTitle");
    add(ACCOUNT_LOCKED_ALERT, "account-locked", SECURITY, null, Audience.USER);
    add(ACCOUNT_DELETION_COMPLETED, "account-deletion-completed", ACCOUNT, null, Audience.SEEKER);
  }

  private NotificationCatalog() {}

  /** The row of a type. */
  public static Entry of(NotificationType type) {
    return ROWS.get(type);
  }

  /** The catalog type that uses the template key, if any. */
  public static Optional<Entry> byTemplateKey(TemplateKey key) {
    return ROWS.values().stream().filter(e -> e.templateKey().equals(key)).findFirst();
  }

  /** All rows in type order. */
  public static List<Entry> all() {
    return List.copyOf(ROWS.values());
  }
}
