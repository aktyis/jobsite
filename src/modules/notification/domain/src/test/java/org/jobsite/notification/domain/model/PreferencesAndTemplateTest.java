package org.jobsite.notification.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.policy.TemplateCatalogSpec;
import org.junit.jupiter.api.Test;

/** Preference rules (mandatory, channel limits, effective values) and template validation. */
class PreferencesAndTemplateTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final NotificationType TYPE = NotificationType.NEW_MATCH;
  private static final UserAccountId USER = new UserAccountId(UUID.randomUUID());

  private static ChannelRow row(
      ChannelMode email, ChannelMode inApp, EmailFrequency f, boolean mandatory) {
    return new ChannelRow(TYPE, email, ChannelMode.NOT_ALLOWED, inApp, f, false, mandatory);
  }

  private static final ChannelRow OPEN =
      row(ChannelMode.ALLOWED_ON, ChannelMode.ALLOWED_OFF, EmailFrequency.DIGEST, false);
  private static final ChannelRow MANDATORY =
      row(ChannelMode.ALLOWED_ON, ChannelMode.ALLOWED_ON, EmailFrequency.IMMEDIATE, true);

  @Test
  void initialPreferencesAreEmpty() {
    NotificationPreferences p = NotificationPreferences.initial(USER);
    assertThat(p.byType()).isEmpty();
    assertThat(p.smsOptIn().optedIn()).isFalse();
    assertThat(p.userAccountId()).isEqualTo(USER);
    assertThat(p.version()).isZero();
    assertThat(p.stored(TYPE)).isEmpty();
  }

  @Test
  void restoreKeepsVersionAndValues() {
    NotificationPreferences p =
        NotificationPreferences.restore(
            USER,
            Map.of(TYPE, new TypePreference(true, true, EmailFrequency.DIGEST)),
            new SmsOptIn(true, NOW),
            9);
    assertThat(p.version()).isEqualTo(9);
    assertThat(p.byType()).containsKey(TYPE);
    assertThat(p.smsOptIn().optedIn()).isTrue();
    assertThat(p.stored(TYPE)).isPresent();
  }

  @Test
  void changeStoresValidPreferenceAndRefusesInvalid() {
    NotificationPreferences p = NotificationPreferences.initial(USER);
    TypePreference ok = new TypePreference(true, true, EmailFrequency.IMMEDIATE);
    assertThat(p.change(TYPE, ok, OPEN).isSuccess()).isTrue();
    assertThat(p.stored(TYPE)).contains(ok);
    ChannelRow noInApp =
        row(ChannelMode.ALLOWED_ON, ChannelMode.NOT_ALLOWED, EmailFrequency.IMMEDIATE, false);
    NotificationPreferences q = NotificationPreferences.initial(USER);
    assertThat(q.change(TYPE, ok, noInApp).isFailure()).isTrue();
    assertThat(q.byType()).isEmpty();
  }

  @Test
  void checkEnforcesMandatoryAndChannelLimits() {
    TypePreference off = new TypePreference(false, false, EmailFrequency.IMMEDIATE);
    TypePreference on = new TypePreference(true, true, EmailFrequency.IMMEDIATE);
    assertThat(NotificationPreferences.check(TYPE, off, MANDATORY).isFailure()).isTrue();
    assertThat(
            NotificationPreferences.check(
                    TYPE, new TypePreference(false, true, EmailFrequency.IMMEDIATE), MANDATORY)
                .isFailure())
        .isTrue();
    assertThat(
            NotificationPreferences.check(
                    TYPE, new TypePreference(true, false, EmailFrequency.IMMEDIATE), MANDATORY)
                .isFailure())
        .isTrue();
    assertThat(NotificationPreferences.check(TYPE, on, MANDATORY).isSuccess()).isTrue();
    ChannelRow emailOnlyMandatory =
        row(ChannelMode.ALLOWED_ON, ChannelMode.NOT_ALLOWED, EmailFrequency.IMMEDIATE, true);
    assertThat(
            NotificationPreferences.check(
                    TYPE,
                    new TypePreference(true, false, EmailFrequency.IMMEDIATE),
                    emailOnlyMandatory)
                .isSuccess())
        .isTrue();
    ChannelRow noEmail =
        row(ChannelMode.NOT_ALLOWED, ChannelMode.ALLOWED_ON, EmailFrequency.IMMEDIATE, false);
    assertThat(NotificationPreferences.check(TYPE, on, noEmail).isFailure()).isTrue();
    assertThat(
            NotificationPreferences.check(
                    TYPE, new TypePreference(false, true, EmailFrequency.IMMEDIATE), noEmail)
                .isSuccess())
        .isTrue();
    assertThat(NotificationPreferences.check(TYPE, off, OPEN).isSuccess()).isTrue();
  }

  @Test
  void unsubscribeSwitchesEmailOffButKeepsInAppAndFrequency() {
    NotificationPreferences p = NotificationPreferences.initial(USER);
    assertThat(p.unsubscribeEmail(TYPE, OPEN).isSuccess()).isTrue();
    TypePreference stored = p.stored(TYPE).orElseThrow();
    assertThat(stored.emailEnabled()).isFalse();
    assertThat(stored.inAppEnabled()).isFalse();
    assertThat(stored.emailFrequency()).isEqualTo(EmailFrequency.DIGEST);
    p.change(TYPE, new TypePreference(true, true, EmailFrequency.IMMEDIATE), OPEN);
    p.unsubscribeEmail(TYPE, OPEN);
    assertThat(p.stored(TYPE).orElseThrow().inAppEnabled()).isTrue();
    assertThat(p.stored(TYPE).orElseThrow().emailFrequency()).isEqualTo(EmailFrequency.IMMEDIATE);
    assertThat(p.unsubscribeEmail(TYPE, MANDATORY).isFailure()).isTrue();
  }

  @Test
  void effectiveUsesDefaultsStoredValuesAndMandatoryRules() {
    NotificationPreferences p = NotificationPreferences.initial(USER);
    TypePreference d = p.effective(TYPE, OPEN);
    assertThat(d.emailEnabled()).isTrue();
    assertThat(d.inAppEnabled()).isFalse();
    assertThat(d.emailFrequency()).isEqualTo(EmailFrequency.DIGEST);
    TypePreference m = p.effective(TYPE, MANDATORY);
    assertThat(m.emailEnabled()).isTrue();
    assertThat(m.inAppEnabled()).isTrue();
    assertThat(m.emailFrequency()).isEqualTo(EmailFrequency.IMMEDIATE);
    p.change(TYPE, new TypePreference(false, true, EmailFrequency.IMMEDIATE), OPEN);
    TypePreference s = p.effective(TYPE, OPEN);
    assertThat(s.emailEnabled()).isFalse();
    assertThat(s.inAppEnabled()).isTrue();
    assertThat(s.emailFrequency()).isEqualTo(EmailFrequency.IMMEDIATE);
    NotificationPreferences q =
        NotificationPreferences.restore(
            USER,
            Map.of(TYPE, new TypePreference(true, true, EmailFrequency.DIGEST)),
            new SmsOptIn(false, null),
            0);
    assertThat(q.effective(TYPE, MANDATORY).emailFrequency()).isEqualTo(EmailFrequency.DIGEST);
    ChannelRow noEmail =
        row(ChannelMode.NOT_ALLOWED, ChannelMode.ALLOWED_ON, EmailFrequency.IMMEDIATE, false);
    assertThat(q.effective(TYPE, noEmail).emailEnabled()).isFalse();
    assertThat(q.effective(TYPE, noEmail).inAppEnabled()).isTrue();
  }

  @Test
  void smsOptInRecordsTheMoment() {
    NotificationPreferences p = NotificationPreferences.initial(USER);
    p.changeSmsOptIn(true, NOW);
    assertThat(p.smsOptIn().optedIn()).isTrue();
    assertThat(p.smsOptIn().changedAt()).isEqualTo(NOW);
  }

  // ------------------------------------------------------------------ template

  private static final TemplateKey KEY = new TemplateKey("new-match");
  private static final Set<String> ALLOWED = Set.of("jobTitle");

  private static Result2 create(Channel channel, String subject, String body) {
    return new Result2(
        NotificationTemplate.create(
            new TemplateId(UUID.randomUUID()),
            KEY,
            channel,
            Language.EN,
            subject,
            body,
            ALLOWED,
            USER,
            NOW));
  }

  private record Result2(org.jobsite.buildingblocks.domain.Result<NotificationTemplate> r) {
    boolean ok() {
      return r.isSuccess();
    }
  }

  @Test
  void validTemplatesAreCreated() {
    Result2 email = create(Channel.EMAIL, "Hello {{jobTitle}}", "Body {{jobTitle}}");
    assertThat(email.ok()).isTrue();
    NotificationTemplate t = email.r().value();
    assertThat(t.updatedAt()).isEqualTo(NOW);
    assertThat(t.version()).isZero();
    assertThat(t.subject()).isEqualTo("Hello {{jobTitle}}");
    Result2 sms = create(Channel.SMS, "ignored", "Body");
    assertThat(sms.r().value().subject()).isNull();
  }

  @Test
  void bodyAndSubjectLimitsAreBoundaries() {
    assertThat(create(Channel.EMAIL, "s", "x".repeat(10_000)).ok()).isTrue();
    assertThat(create(Channel.EMAIL, "s", "x".repeat(10_001)).ok()).isFalse();
    assertThat(create(Channel.SMS, null, "x".repeat(480)).ok()).isTrue();
    assertThat(create(Channel.SMS, null, "x".repeat(481)).ok()).isFalse();
    assertThat(create(Channel.EMAIL, "s".repeat(300), "b").ok()).isTrue();
    assertThat(create(Channel.EMAIL, "s".repeat(301), "b").ok()).isFalse();
    assertThat(create(Channel.IN_APP, "s".repeat(301), "b").ok()).isFalse();
  }

  @Test
  void requiredPartsAndPlaceholders() {
    assertThat(create(Channel.EMAIL, "s", null).ok()).isFalse();
    assertThat(create(Channel.EMAIL, "s", " ").ok()).isFalse();
    assertThat(create(Channel.EMAIL, null, "b").ok()).isFalse();
    assertThat(create(Channel.EMAIL, " ", "b").ok()).isFalse();
    assertThat(create(Channel.IN_APP, null, "b").ok()).isFalse();
    assertThat(create(Channel.SMS, null, "b").ok()).isTrue();
    assertThat(create(Channel.EMAIL, "s", "{{unknown}}").ok()).isFalse();
    assertThat(create(Channel.EMAIL, "{{unknown}}", "b").ok()).isFalse();
    assertThat(create(Channel.SMS, null, "{{unknown}}").ok()).isFalse();
    assertThat(create(Channel.SMS, "{{unknown}}", "b").ok()).isTrue();
  }

  @Test
  void updateChangesOnlyWhenValid() {
    NotificationTemplate t = create(Channel.EMAIL, "s", "b").r().value();
    Instant later = NOW.plusSeconds(5);
    UserAccountId admin = new UserAccountId(UUID.randomUUID());
    assertThat(t.update("s2", "b2", ALLOWED, admin, later).isSuccess()).isTrue();
    assertThat(t.subject()).isEqualTo("s2");
    assertThat(t.body()).isEqualTo("b2");
    assertThat(t.updatedBy()).isEqualTo(admin);
    assertThat(t.updatedAt()).isEqualTo(later);
    assertThat(t.update("s3", "{{x}}", ALLOWED, admin, later.plusSeconds(1)).isFailure()).isTrue();
    assertThat(t.body()).isEqualTo("b2");
    assertThat(t.updatedAt()).isEqualTo(later);
  }

  @Test
  void restoreKeepsVersion() {
    NotificationTemplate t =
        NotificationTemplate.restore(
            new TemplateId(UUID.randomUUID()),
            KEY,
            Channel.SMS,
            Language.AR,
            null,
            "b",
            USER,
            NOW,
            4);
    assertThat(t.version()).isEqualTo(4);
    assertThat(t.updatedAt()).isEqualTo(NOW);
  }

  @Test
  void catalogSpecKnowsDigestAndCatalogKeys() {
    assertThat(TemplateCatalogSpec.isKnown(TemplateCatalogSpec.DIGEST)).isTrue();
    assertThat(TemplateCatalogSpec.isKnown(KEY)).isTrue();
    assertThat(TemplateCatalogSpec.isKnown(new TemplateKey("nope"))).isFalse();
    assertThat(TemplateCatalogSpec.allowedParams(TemplateCatalogSpec.DIGEST))
        .containsExactlyInAnyOrder("unsubscribeUrl", "items");
    assertThat(TemplateCatalogSpec.allowedParams(KEY)).isNotEmpty();
    assertThat(TemplateCatalogSpec.allowedParams(new TemplateKey("nope"))).isEmpty();
  }

  @Test
  void dispatchSummaryAddsEveryCounter() {
    DispatchSummary a = new DispatchSummary(1, 2, 3, 4);
    DispatchSummary b = new DispatchSummary(10, 20, 30, 40);
    assertThat(a.plus(b)).isEqualTo(new DispatchSummary(11, 22, 33, 44));
    assertThat(DispatchSummary.NONE.plus(a)).isEqualTo(a);
  }
}
