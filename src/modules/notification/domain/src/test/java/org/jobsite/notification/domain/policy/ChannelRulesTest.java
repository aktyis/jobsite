package org.jobsite.notification.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TypePreference;
import org.junit.jupiter.api.Test;

/** Channel selection, e-mail frequency, daily limit and reason texts. */
class ChannelRulesTest {

  private static ChannelRow row(
      ChannelMode email,
      ChannelMode sms,
      ChannelMode inApp,
      boolean essential,
      boolean mandatory,
      EmailFrequency f) {
    return new ChannelRow(NotificationType.NEW_MATCH, email, sms, inApp, f, essential, mandatory);
  }

  private static final SmsOptIn OFF = new SmsOptIn(false, null);
  private static final SmsOptIn ON = new SmsOptIn(true, null);

  @Test
  void defaultsApplyWithoutAPreference() {
    ChannelRow r =
        row(
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_OFF,
            false,
            false,
            EmailFrequency.IMMEDIATE);
    assertThat(ChannelSelection.select(r, Optional.empty(), OFF)).containsExactly(Channel.EMAIL);
    ChannelRow r2 =
        row(
            ChannelMode.ALLOWED_OFF,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            false,
            false,
            EmailFrequency.IMMEDIATE);
    assertThat(ChannelSelection.select(r2, Optional.empty(), OFF)).containsExactly(Channel.IN_APP);
  }

  @Test
  void preferenceOverridesDefaultsButNotTheRowLimits() {
    ChannelRow r =
        row(
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            false,
            false,
            EmailFrequency.IMMEDIATE);
    assertThat(
            ChannelSelection.select(
                r, Optional.of(new TypePreference(false, true, EmailFrequency.IMMEDIATE)), OFF))
        .containsExactly(Channel.IN_APP);
    assertThat(
            ChannelSelection.select(
                r, Optional.of(new TypePreference(true, false, EmailFrequency.IMMEDIATE)), OFF))
        .containsExactly(Channel.EMAIL);
    ChannelRow noEmail =
        row(
            ChannelMode.NOT_ALLOWED,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.NOT_ALLOWED,
            false,
            false,
            EmailFrequency.IMMEDIATE);
    assertThat(
            ChannelSelection.select(
                noEmail, Optional.of(new TypePreference(true, true, EmailFrequency.IMMEDIATE)), ON))
        .isEmpty();
  }

  @Test
  void mandatoryIgnoresPreferences() {
    ChannelRow r =
        row(
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            false,
            true,
            EmailFrequency.IMMEDIATE);
    assertThat(
            ChannelSelection.select(
                r, Optional.of(new TypePreference(false, false, EmailFrequency.IMMEDIATE)), OFF))
        .containsExactlyInAnyOrder(Channel.EMAIL, Channel.IN_APP);
  }

  @Test
  void smsNeedsEssentialOrOptIn() {
    ChannelRow essential =
        row(
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            true,
            false,
            EmailFrequency.IMMEDIATE);
    assertThat(ChannelSelection.select(essential, Optional.empty(), OFF))
        .containsExactly(Channel.SMS);
    ChannelRow optIn =
        row(
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            false,
            false,
            EmailFrequency.IMMEDIATE);
    assertThat(ChannelSelection.select(optIn, Optional.empty(), OFF)).isEmpty();
    assertThat(ChannelSelection.select(optIn, Optional.empty(), ON)).containsExactly(Channel.SMS);
    assertThat(ChannelSelection.select(optIn, Optional.empty(), ON)).isInstanceOf(Set.class);
  }

  private static final ChannelRow PLAIN =
      row(
          ChannelMode.ALLOWED_ON,
          ChannelMode.NOT_ALLOWED,
          ChannelMode.ALLOWED_ON,
          false,
          false,
          EmailFrequency.DIGEST);

  @Test
  void frequencyRules() {
    TypePreference immediate = new TypePreference(true, true, EmailFrequency.IMMEDIATE);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.NEW_MATCH, PLAIN, Optional.empty(), Optional.empty()))
        .isEqualTo(EmailFrequency.DIGEST);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.NEW_MATCH, PLAIN, Optional.of(immediate), Optional.empty()))
        .isEqualTo(EmailFrequency.IMMEDIATE);
    ChannelRow mandatory =
        row(
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            false,
            true,
            EmailFrequency.DIGEST);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.NEW_MATCH, mandatory, Optional.empty(), Optional.empty()))
        .isEqualTo(EmailFrequency.IMMEDIATE);
    for (NotificationType t :
        new NotificationType[] {
          NotificationType.ACCOUNT_DELETION_CONFIRMATION,
          NotificationType.ACCOUNT_DELETION_COMPLETED
        }) {
      assertThat(EmailFrequencyRule.frequency(t, PLAIN, Optional.empty(), Optional.empty()))
          .isEqualTo(EmailFrequency.IMMEDIATE);
    }
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.SAVED_SEARCH_ALERT,
                PLAIN,
                Optional.of(immediate),
                Optional.of("DIGEST")))
        .isEqualTo(EmailFrequency.DIGEST);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.SAVED_SEARCH_ALERT,
                PLAIN,
                Optional.empty(),
                Optional.of("IMMEDIATE")))
        .isEqualTo(EmailFrequency.IMMEDIATE);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.SAVED_SEARCH_ALERT, PLAIN, Optional.empty(), Optional.of("weird")))
        .isEqualTo(EmailFrequency.IMMEDIATE);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.SAVED_SEARCH_ALERT,
                PLAIN,
                Optional.of(immediate),
                Optional.empty()))
        .isEqualTo(EmailFrequency.IMMEDIATE);
    assertThat(
            EmailFrequencyRule.frequency(
                NotificationType.NEW_MATCH, PLAIN, Optional.empty(), Optional.of("IMMEDIATE")))
        .isEqualTo(EmailFrequency.DIGEST);
  }

  @Test
  void dailyLimitBoundary() {
    RateLimitRule rule = new RateLimitRule(20);
    assertThat(rule.overDailyLimit(PLAIN, 19)).isFalse();
    assertThat(rule.overDailyLimit(PLAIN, 20)).isTrue();
    assertThat(rule.overDailyLimit(PLAIN, 21)).isTrue();
    ChannelRow mandatory =
        row(
            ChannelMode.ALLOWED_ON,
            ChannelMode.NOT_ALLOWED,
            ChannelMode.ALLOWED_ON,
            false,
            true,
            EmailFrequency.IMMEDIATE);
    assertThat(rule.overDailyLimit(mandatory, 500)).isFalse();
    assertThat(new RateLimitRule(1).overDailyLimit(PLAIN, 0)).isFalse();
    assertThat(new RateLimitRule(1).overDailyLimit(PLAIN, 1)).isTrue();
    assertThatThrownBy(() -> new RateLimitRule(0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void reasonTexts() {
    assertThat(ReasonTextCatalog.text("POLICY_VIOLATION", Language.EN))
        .isEqualTo("The posting violates the platform rules.");
    assertThat(ReasonTextCatalog.text("POLICY_VIOLATION", Language.AR))
        .isNotEqualTo(ReasonTextCatalog.text("POLICY_VIOLATION", Language.EN));
    assertThat(ReasonTextCatalog.text("LABOR_LAW_VIOLATION", Language.EN)).contains("labor law");
    assertThat(ReasonTextCatalog.text("INAPPROPRIATE_CONTENT", Language.EN))
        .contains("inappropriate");
    assertThat(ReasonTextCatalog.text("MISLEADING_OR_FRAUDULENT", Language.EN))
        .contains("fraudulent");
    assertThat(ReasonTextCatalog.text("DISCRIMINATORY_REQUIREMENT", Language.EN))
        .contains("discriminatory");
    assertThat(ReasonTextCatalog.text("POLITICALLY_SENSITIVE_CONTENT", Language.EN))
        .contains("politically");
    assertThat(ReasonTextCatalog.text("???", Language.EN)).contains("moderator");
    assertThat(ReasonTextCatalog.text(null, Language.EN)).contains("moderator");
    assertThat(ReasonTextCatalog.text(null, Language.AR))
        .isNotEqualTo(ReasonTextCatalog.text(null, Language.EN));
  }

  @Test
  void reasonIsLocalizedOnlyForSuspendedJobs() {
    Map<String, String> params = Map.of("reason", "POLICY_VIOLATION", "x", "y");
    Map<String, String> out =
        ReasonTextCatalog.forRendering(NotificationType.JOB_SUSPENDED, params, Language.EN);
    assertThat(out)
        .containsEntry("reason", "The posting violates the platform rules.")
        .containsEntry("x", "y");
    assertThat(ReasonTextCatalog.forRendering(NotificationType.NEW_MATCH, params, Language.EN))
        .isSameAs(params);
    Map<String, String> noReason = Map.of("x", "y");
    assertThat(
            ReasonTextCatalog.forRendering(NotificationType.JOB_SUSPENDED, noReason, Language.EN))
        .isSameAs(noReason);
  }
}
