package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.integration.support.NotificationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * What the module configurations register with Spring: the subscriber registry (AC-BC15-01, plan
 * S8) and the production channel policy the context loaded (T-BC15-U16 on the real YAML,
 * AC-BC15-02, AC-BC15-09, AC-BC15-15).
 */
class WiringIT extends NotificationIntegrationTest {

  private static final Set<NotificationType> MANDATORY =
      EnumSet.of(
          NotificationType.ACCOUNT_LOCKED_ALERT,
          NotificationType.ACCOUNT_DELETION_CONFIRMATION,
          NotificationType.ACCOUNT_DELETION_COMPLETED,
          NotificationType.JOB_SUSPENDED,
          NotificationType.EMPLOYER_VERIFICATION_REJECTED,
          NotificationType.EMPLOYER_VERIFICATION_REVOKED);

  private static final Set<NotificationType> NO_IN_APP =
      EnumSet.of(
          NotificationType.ACCOUNT_LOCKED_ALERT,
          NotificationType.ACCOUNT_DELETION_CONFIRMATION,
          NotificationType.ACCOUNT_DELETION_COMPLETED);

  @Autowired private List<HandlerSet> handlerSets;
  @Autowired private ChannelPolicy channelPolicy;

  @Test
  @DisplayName(
      "plan S8 package §9.1 the module's HandlerSet bean has event handlers named notification.On<Event> for exactly the 25 consumed events and for nothing else")
  void subscriberRegistry() {
    HandlerSet mine =
        handlerSets.stream()
            .filter(h -> h.module().equals(new ModuleId("notification")))
            .findFirst()
            .orElseThrow();

    assertThat(
            mine.eventHandlers().stream()
                .map(IntegrationEventHandler::name)
                .collect(Collectors.toSet()))
        .isEqualTo(
            Set.of(
                "notification.OnJobSeekerRegistered",
                "notification.OnOnboardingLevelCompleted",
                "notification.OnAccountDeletionRequested",
                "notification.OnJobSeekerDeactivated",
                "notification.OnJobSeekerReactivated",
                "notification.OnAccountDeletionCompleted",
                "notification.OnResumeParsed",
                "notification.OnResumeParsingFailed",
                "notification.OnMatchGenerated",
                "notification.OnShortlistGenerated",
                "notification.OnWeeklyRecommendationsIssued",
                "notification.OnEmployerRegistered",
                "notification.OnEmployerVerified",
                "notification.OnEmployerVerificationFailed",
                "notification.OnEmployerDeactivated",
                "notification.OnEmployerVerificationRejected",
                "notification.OnEmployerVerificationRevoked",
                "notification.OnEmployerReactivated",
                "notification.OnJobDeadlineExtended",
                "notification.OnJobExpired",
                "notification.OnJobSuspended",
                "notification.OnSavedSearchMatched",
                "notification.OnJobApplied",
                "notification.OnApplicationStatusChanged",
                "notification.OnAccountLocked"));
    assertThat(mine.eventHandlers()).hasSize(25);
  }

  @Test
  @DisplayName(
      "T-BC15-U16 AC-BC15-02 AC-BC15-09 AC-BC15-15 the ChannelPolicy the context loaded from the production channel-policy.yml equals package §5.4 with the erratum of 2026-12-23: one row per catalog type (25); EMAIL ALLOWED_ON everywhere; SMS ALLOWED_ON only for ACCOUNT_LOCKED_ALERT (essential); IN_APP NOT_ALLOWED only for the account locked alert and the two deletion types; mandatory exactly for the six types; default frequency DIGEST for NEW_MATCH and IMMEDIATE for every other type (SAVED_SEARCH_ALERT too: its payload delivery overrides the row default)")
  void productionPolicy() {
    assertThat(channelPolicy.rows()).hasSize(25);
    assertThat(channelPolicy.rows().keySet()).isEqualTo(EnumSet.allOf(NotificationType.class));
    for (NotificationType type : NotificationType.values()) {
      ChannelRow row = channelPolicy.row(type);
      assertThat(row.type()).isEqualTo(type);
      assertThat(row.email()).as("%s email", type).isEqualTo(ChannelMode.ALLOWED_ON);
      assertThat(row.sms())
          .as("%s sms", type)
          .isEqualTo(
              type == NotificationType.ACCOUNT_LOCKED_ALERT
                  ? ChannelMode.ALLOWED_ON
                  : ChannelMode.NOT_ALLOWED);
      assertThat(row.inApp())
          .as("%s inApp", type)
          .isEqualTo(NO_IN_APP.contains(type) ? ChannelMode.NOT_ALLOWED : ChannelMode.ALLOWED_ON);
      assertThat(row.essential())
          .as("%s essential", type)
          .isEqualTo(type == NotificationType.ACCOUNT_LOCKED_ALERT);
      assertThat(row.mandatory()).as("%s mandatory", type).isEqualTo(MANDATORY.contains(type));
      assertThat(row.defaultEmailFrequency())
          .as("%s frequency", type)
          .isEqualTo(
              type == NotificationType.NEW_MATCH
                  ? EmailFrequency.DIGEST
                  : EmailFrequency.IMMEDIATE);
    }
  }
}
