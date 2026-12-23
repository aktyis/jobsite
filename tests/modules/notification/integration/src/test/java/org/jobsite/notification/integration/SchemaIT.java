package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.notification.integration.support.NotificationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Flyway schema {@code notification}: T-BC15-I01 (AC-BC15-05, AC-BC15-17, INV-BC15-07). */
class SchemaIT extends NotificationIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "notification_template",
          "notification_preference",
          "notification_preferences",
          "in_app_notification",
          "delivery",
          "digest_item",
          "pending_deletion_confirmation",
          "outbox",
          "inbox");

  /**
   * The 25 catalog template keys of package §5.4 / the seeded templates (Fixtures of the acceptance
   * project).
   */
  private static final Set<String> CATALOG_KEYS =
      Set.of(
          "seeker-welcome",
          "onboarding-next-level",
          "account-deletion-requested",
          "seeker-deactivated",
          "seeker-reactivated",
          "cv-review-requested",
          "cv-parsing-failed",
          "new-match",
          "shortlist-ready",
          "weekly-recommendations",
          "employer-welcome",
          "employer-verified",
          "employer-verification-manual-review",
          "employer-verification-rejected",
          "employer-verification-revoked",
          "employer-deactivated",
          "employer-reactivated",
          "job-expired-renewal",
          "job-suspended",
          "saved-search-alert",
          "application-confirmation",
          "new-application",
          "application-status-changed",
          "account-locked",
          "account-deletion-completed");

  /** Keys of the catalog whose policy row allows IN_APP (package §5.4). */
  private static final Set<String> NO_IN_APP =
      Set.of("account-deletion-requested", "account-locked", "account-deletion-completed");

  @Test
  @DisplayName(
      "T-BC15-I01 the migrations V1 to V5 created every table of package §11 in schema notification, together with the kernel outbox and inbox")
  void migrationCreatedTheTables() {
    List<String> present =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'notification'")
            .query(String.class)
            .list();

    assertThat(present).containsAll(TABLES);
  }

  @Test
  @DisplayName(
      "T-BC15-I01 the named indexes of package §11 exist: uq_template, uq_in_app_source, ix_in_app_recipient, ix_in_app_unread, uq_delivery_source, ix_delivery_due, ix_delivery_search, ix_delivery_type_status, uq_digest_source, ix_digest_pending, ix_pdc_sweep")
  void indexesExist() {
    List<String> names =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'notification'")
            .query(String.class)
            .list();

    assertThat(names)
        .contains(
            "uq_template",
            "uq_in_app_source",
            "ix_in_app_recipient",
            "ix_in_app_unread",
            "uq_delivery_source",
            "ix_delivery_due",
            "ix_delivery_search",
            "ix_delivery_type_status",
            "uq_digest_source",
            "ix_digest_pending",
            "ix_pdc_sweep");
  }

  @Test
  @DisplayName(
      "T-BC15-I01 the partial indexes are partial as package §11 says: ix_delivery_due on PENDING, ix_in_app_unread on unread and not deleted, ix_in_app_recipient on not deleted, uq_delivery_source on a non-null source event, ix_digest_pending on not digested, ix_pdc_sweep on not erased")
  void partialIndexPredicates() {
    assertThat(indexDef("ix_delivery_due")).contains("WHERE").contains("PENDING");
    assertThat(indexDef("ix_in_app_unread"))
        .contains("WHERE")
        .contains("read_at IS NULL")
        .contains("deleted_at IS NULL");
    assertThat(indexDef("ix_in_app_recipient")).contains("WHERE").contains("deleted_at IS NULL");
    assertThat(indexDef("uq_delivery_source"))
        .contains("WHERE")
        .contains("source_event_id IS NOT NULL");
    assertThat(indexDef("ix_digest_pending")).contains("WHERE").contains("digested_at IS NULL");
    assertThat(indexDef("ix_pdc_sweep")).contains("WHERE").contains("erased_at IS NULL");
    assertThat(indexDef("uq_template"))
        .contains("UNIQUE")
        .contains("template_key")
        .contains("channel")
        .contains("language");
  }

  private String indexDef(String name) {
    return jdbc.sql(
            "SELECT indexdef FROM pg_indexes WHERE schemaname = 'notification' AND indexname = ?")
        .param(1, name)
        .query(String.class)
        .single();
  }

  @Test
  @DisplayName(
      "T-BC15-I01 AC-BC15-05 seed completeness: every catalog key has an AR and an EN template for each channel its policy row allows (EMAIL for all 25, IN_APP for all but the two deletion types and the account locked alert, SMS for account-locked), and the digest key has EMAIL AR and EN")
  void seedCompleteness() {
    List<String> rows =
        jdbc.sql(
                "SELECT template_key || '|' || channel || '|' || language FROM notification.notification_template")
            .query(String.class)
            .list();
    Set<String> have = rows.stream().collect(Collectors.toSet());

    for (String key : CATALOG_KEYS) {
      for (String lang : List.of("AR", "EN")) {
        assertThat(have).as("%s EMAIL %s", key, lang).contains(key + "|EMAIL|" + lang);
        if (NO_IN_APP.contains(key)) {
          assertThat(have).as("%s IN_APP %s", key, lang).doesNotContain(key + "|IN_APP|" + lang);
        } else {
          assertThat(have).as("%s IN_APP %s", key, lang).contains(key + "|IN_APP|" + lang);
        }
        if (key.equals("account-locked")) {
          assertThat(have).as("%s SMS %s", key, lang).contains(key + "|SMS|" + lang);
        } else {
          assertThat(have).as("%s SMS %s", key, lang).doesNotContain(key + "|SMS|" + lang);
        }
      }
    }
    assertThat(have).contains("digest|EMAIL|AR", "digest|EMAIL|EN");
  }

  @Test
  @DisplayName(
      "T-BC15-I01 G-XQ-09 AC-BC15-05 no seeded template mentions a personal-name placeholder ({{name}}, {{firstName}}, {{lastName}}, {{fullName}})")
  void noPersonalNamePlaceholders() {
    List<String> bodies =
        jdbc.sql(
                "SELECT coalesce(subject, '') || ' ' || body FROM notification.notification_template")
            .query(String.class)
            .list();

    assertThat(bodies).isNotEmpty();
    assertThat(bodies)
        .noneMatch(b -> b.matches("(?s).*\\{\\{\\s*(name|firstName|lastName|fullName)\\s*}}.*"));
    assertThat(bodies).noneMatch(b -> b.isBlank());
  }

  @Test
  @DisplayName(
      "T-BC15-I01 AC-BC15-17 INV-BC15-07 the only column named like an email or a mobile number in schema notification is pending_deletion_confirmation.email (columns such as email_enabled and email_frequency of notification_preference are preferences, not contact data)")
  void onlyTheSnapshotHoldsContactData() {
    List<String> columns =
        jdbc.sql(
                "SELECT table_name || '.' || column_name FROM information_schema.columns WHERE"
                    + " table_schema = 'notification' AND (column_name ~* '(^|_)(email|mobile|phone)(_address|_number)?$')")
            .query(String.class)
            .list();

    assertThat(columns).containsExactly("pending_deletion_confirmation.email");
  }

  @Test
  @DisplayName(
      "T-BC15-I01 package §11 no foreign key of a notification table points to another schema, and digest_item.digest_delivery_id references delivery")
  void foreignKeys() {
    String fks =
        "SELECT t.relname || '->' || r.relname FROM pg_constraint c"
            + " JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace"
            + " JOIN pg_class r ON r.oid = c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace"
            + " WHERE c.contype = 'f' AND n.nspname = 'notification'";

    assertThat(count("SELECT count(*) FROM (" + fks + " AND rn.nspname <> 'notification') x"))
        .isZero();
    assertThat(jdbc.sql(fks).query(String.class).list()).contains("digest_item->delivery");
  }
}
