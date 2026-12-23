package org.jobsite.notification.acceptance.support;

import static org.jobsite.notification.domain.model.NotificationCategory.ACCOUNT;
import static org.jobsite.notification.domain.model.NotificationCategory.APPLICATION;
import static org.jobsite.notification.domain.model.NotificationCategory.JOB;
import static org.jobsite.notification.domain.model.NotificationCategory.MATCH;
import static org.jobsite.notification.domain.model.NotificationCategory.MODERATION;
import static org.jobsite.notification.domain.model.NotificationCategory.PROFILE;
import static org.jobsite.notification.domain.model.NotificationCategory.SECURITY;
import static org.jobsite.notification.domain.model.NotificationCategory.VERIFICATION;
import static org.jobsite.notification.domain.model.NotificationType.*;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationCategory;
import org.jobsite.notification.domain.model.NotificationType;

/**
 * The production channel policy and the catalog as package §5.4 states them, with the six mandatory
 * types of the 2026-12-23 erratum (G0 §I, BC15-Q12), and the test templates derived from it. The
 * acceptance tests have no YAML loader; the production file is checked against the same table in
 * the integration tests (WiringIT).
 */
public final class Fixtures {

  /** One catalog row (type, template key, category, action path) plus its policy row. */
  public record Spec(
      NotificationType type,
      String key,
      NotificationCategory category,
      String actionPath,
      boolean inApp,
      boolean sms,
      EmailFrequency frequency,
      boolean mandatory,
      List<String> params) {}

  private static final List<Spec> SPECS = new ArrayList<>();

  private static void add(
      NotificationType type,
      String key,
      NotificationCategory category,
      String actionPath,
      boolean inApp,
      EmailFrequency frequency,
      boolean mandatory,
      String... params) {
    SPECS.add(
        new Spec(
            type,
            key,
            category,
            actionPath,
            inApp,
            type == ACCOUNT_LOCKED_ALERT,
            frequency,
            mandatory,
            List.of(params)));
  }

  static {
    EmailFrequency imm = EmailFrequency.IMMEDIATE;
    add(SEEKER_WELCOME, "seeker-welcome", ACCOUNT, "/profile", true, imm, false);
    add(ONBOARDING_NUDGE, "onboarding-next-level", PROFILE, "/profile", true, imm, false, "level");
    add(
        ACCOUNT_DELETION_CONFIRMATION,
        "account-deletion-requested",
        ACCOUNT,
        null,
        false,
        imm,
        true);
    add(SEEKER_DEACTIVATED, "seeker-deactivated", ACCOUNT, null, true, imm, false, "byAdmin");
    add(SEEKER_REACTIVATED, "seeker-reactivated", ACCOUNT, "/profile", true, imm, false, "byAdmin");
    add(
        CV_REVIEW_REQUESTED,
        "cv-review-requested",
        PROFILE,
        "/profile/cv-review",
        true,
        imm,
        false,
        "needsReviewCount");
    add(CV_PARSING_FAILED, "cv-parsing-failed", PROFILE, "/profile", true, imm, false);
    add(
        NEW_MATCH,
        "new-match",
        MATCH,
        "/jobs/{jobPostingId}",
        true,
        EmailFrequency.DIGEST,
        false,
        "jobTitle",
        "matchScore");
    add(
        SHORTLIST_READY,
        "shortlist-ready",
        MATCH,
        "/employer/jobs/{jobPostingId}/shortlist",
        true,
        imm,
        false,
        "candidateCount",
        "jobTitle");
    add(
        WEEKLY_RECOMMENDATIONS,
        "weekly-recommendations",
        MATCH,
        "/recommendations",
        true,
        imm,
        false,
        "count");
    add(EMPLOYER_WELCOME, "employer-welcome", ACCOUNT, "/employer", true, imm, false);
    add(EMPLOYER_VERIFIED, "employer-verified", VERIFICATION, "/employer", true, imm, false);
    add(
        EMPLOYER_VERIFICATION_PENDING,
        "employer-verification-manual-review",
        VERIFICATION,
        "/employer/verification",
        true,
        imm,
        false);
    add(
        EMPLOYER_VERIFICATION_REJECTED,
        "employer-verification-rejected",
        VERIFICATION,
        "/employer/verification",
        true,
        imm,
        true,
        "reason");
    add(
        EMPLOYER_VERIFICATION_REVOKED,
        "employer-verification-revoked",
        VERIFICATION,
        "/employer/verification",
        true,
        imm,
        true,
        "reason");
    add(EMPLOYER_DEACTIVATED, "employer-deactivated", ACCOUNT, null, true, imm, false, "reason");
    add(EMPLOYER_REACTIVATED, "employer-reactivated", ACCOUNT, "/employer/jobs", true, imm, false);
    add(
        JOB_EXPIRED_RENEWAL_OFFER,
        "job-expired-renewal",
        JOB,
        "/employer/jobs/{jobPostingId}",
        true,
        imm,
        false,
        "jobTitle");
    add(
        JOB_SUSPENDED,
        "job-suspended",
        MODERATION,
        "/employer/jobs/{jobPostingId}",
        true,
        imm,
        true,
        "reason");
    add(
        SAVED_SEARCH_ALERT,
        "saved-search-alert",
        JOB,
        "/jobs/{jobPostingId}",
        true,
        imm,
        false,
        "jobTitle");
    add(
        APPLICATION_CONFIRMATION,
        "application-confirmation",
        APPLICATION,
        "/applications/{applicationId}",
        true,
        imm,
        false,
        "jobTitle");
    add(
        NEW_APPLICATION,
        "new-application",
        APPLICATION,
        "/employer/applications/{applicationId}",
        true,
        imm,
        false,
        "jobTitle");
    add(
        APPLICATION_STATUS_CHANGED,
        "application-status-changed",
        APPLICATION,
        "/applications/{applicationId}",
        true,
        imm,
        false,
        "oldStatus",
        "newStatus",
        "jobTitle");
    add(ACCOUNT_LOCKED_ALERT, "account-locked", SECURITY, null, false, imm, true);
    add(ACCOUNT_DELETION_COMPLETED, "account-deletion-completed", ACCOUNT, null, false, imm, true);
  }

  private Fixtures() {}

  public static List<Spec> specs() {
    return List.copyOf(SPECS);
  }

  public static Spec spec(NotificationType type) {
    return SPECS.stream().filter(s -> s.type() == type).findFirst().orElseThrow();
  }

  /** The six types of the G0 §I answer BC15-Q12. */
  public static final Set<NotificationType> MANDATORY =
      Set.of(
          ACCOUNT_LOCKED_ALERT,
          ACCOUNT_DELETION_CONFIRMATION,
          ACCOUNT_DELETION_COMPLETED,
          JOB_SUSPENDED,
          EMPLOYER_VERIFICATION_REJECTED,
          EMPLOYER_VERIFICATION_REVOKED);

  /** Package §5.4 with the erratum: 25 rows, SMS only for the account locked alert. */
  public static ChannelPolicy productionPolicy() {
    Map<NotificationType, ChannelRow> rows = new EnumMap<>(NotificationType.class);
    for (Spec s : SPECS) {
      rows.put(
          s.type(),
          new ChannelRow(
              s.type(),
              ChannelMode.ALLOWED_ON,
              s.sms() ? ChannelMode.ALLOWED_ON : ChannelMode.NOT_ALLOWED,
              s.inApp() ? ChannelMode.ALLOWED_ON : ChannelMode.NOT_ALLOWED,
              s.frequency(),
              s.type() == ACCOUNT_LOCKED_ALERT,
              s.mandatory()));
    }
    return new ChannelPolicy(rows);
  }

  /** Placeholders of a template key (the fixture bodies use exactly these). */
  public static Map<String, List<String>> paramsByKey() {
    return SPECS.stream()
        .collect(Collectors.toMap(Spec::key, Spec::params, (a, b) -> a, LinkedHashMap::new));
  }
}
