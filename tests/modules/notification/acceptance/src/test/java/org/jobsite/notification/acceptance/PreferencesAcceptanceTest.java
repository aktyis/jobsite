package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.notification.acceptance.support.Codes;
import org.jobsite.notification.acceptance.support.FakeUnsubscribeTokens;
import org.jobsite.notification.acceptance.support.Fixtures;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.application.command.ChangeSmsOptIn;
import org.jobsite.notification.application.command.Unsubscribe;
import org.jobsite.notification.application.command.UpdateNotificationPreferences;
import org.jobsite.notification.application.query.GetNotificationPreferences;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.PreferencesView;
import org.jobsite.notification.domain.model.TypePreference;
import org.jobsite.notification.domain.model.TypePreferenceView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S5: reading and changing preferences, the SMS opt-in, the unsubscribe token and the daily
 * digest.
 */
class PreferencesAcceptanceTest {

  private NotificationHarness h;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
  }

  private PreferencesView preferencesOf(Actor actor) {
    return assertSuccess(h.bus.ask(new GetNotificationPreferences(actor)));
  }

  private static TypePreferenceView row(PreferencesView view, NotificationType type) {
    return view.types().stream().filter(t -> t.type() == type).findFirst().orElseThrow();
  }

  // ------------------------------------------------------------------ A13

  @Test
  @DisplayName(
      "T-BC15-A13 AC-BC15-14 ChangeSmsOptIn(true) with an unverified mobile: NOTIFICATION_MOBILE_NOT_CONFIRMED (invalid state) and nothing stored; with a verified mobile: opted in at the current time")
  void smsOptIn() {
    JobSeekerId unverified = h.seeker();
    JobSeekerId verified = h.seeker();
    h.contact(h.account(unverified), "u@example.ps", true, NotificationHarness.MOBILE, false, null);
    Actor unverifiedActor = h.actorOf(h.account(unverified));
    Actor verifiedActor = h.actorOf(h.account(verified));

    assertFailure(
        h.bus.send(new ChangeSmsOptIn(unverifiedActor, true)),
        Codes.MOBILE_NOT_CONFIRMED,
        ErrorKind.INVALID_STATE);
    assertThat(preferencesOf(unverifiedActor).smsOptIn()).isFalse();

    assertSuccess(h.bus.send(new ChangeSmsOptIn(verifiedActor, true)));

    assertThat(preferencesOf(verifiedActor).smsOptIn()).isTrue();
    assertThat(h.preferences.find(h.account(verified)).orElseThrow().smsOptIn().optedIn()).isTrue();
    assertThat(h.preferences.find(h.account(verified)).orElseThrow().smsOptIn().changedAt())
        .isEqualTo(h.clock.instant());
    assertThat(h.locks.lockCount(h.account(verified))).isPositive();
  }

  @Test
  @DisplayName(
      "T-BC15-A13 US-70 AC2 only opting in needs a verified mobile: opting out works with an unverified mobile")
  void smsOptOutNeedsNoVerifiedMobile() {
    JobSeekerId s = h.seeker();
    Actor actor = h.actorOf(h.account(s));
    assertSuccess(h.bus.send(new ChangeSmsOptIn(actor, true)));
    h.contact(h.account(s), "u@example.ps", true, NotificationHarness.MOBILE, false, null);

    assertSuccess(h.bus.send(new ChangeSmsOptIn(actor, false)));

    assertThat(preferencesOf(actor).smsOptIn()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC15-A13 package §10 ChangeSmsOptIn while the contact lookup is UNAVAILABLE: NOTIFICATION_RECIPIENT_LOOKUP_UNAVAILABLE (unavailable) and nothing stored")
  void smsOptInLookupOutage() {
    JobSeekerId s = h.seeker();
    h.contacts.unavailable(true);

    assertFailure(
        h.bus.send(new ChangeSmsOptIn(h.actorOf(h.account(s)), true)),
        Codes.RECIPIENT_LOOKUP_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);

    h.contacts.unavailable(false);
    assertThat(preferencesOf(h.actorOf(h.account(s))).smsOptIn()).isFalse();
  }

  // ------------------------------------------------------------------ A14

  @Test
  @DisplayName(
      "T-BC15-A14 AC-BC15-06 AC-BC15-08 INV-BC15-11 three digest items for S: DigestScheduler.runOnce creates one EMAIL delivery with the template digest and an unsubscribe link of S, marks the items digested with that delivery, and a second run creates nothing; the digest email carries the link")
  void digestIsSentOnce() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    JobPostingId job = h.employerJob(h.employer(1), "Tailor");
    for (int i = 0; i < 3; i++) {
      h.receiveOk(new MatchGenerated("m" + i, s, job, 60 + i));
    }
    assertThat(h.digestOf(user)).hasSize(3);

    h.digestScheduler.runOnce();

    List<Delivery> digests =
        h.deliveriesOf(user).stream()
            .filter(d -> d.templateKey().value().equals("digest"))
            .toList();
    assertThat(digests).hasSize(1);
    Delivery digest = digests.get(0);
    assertThat(digest.channel()).isEqualTo(Channel.EMAIL);
    assertThat(digest.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(digest.params().get("unsubscribeUrl"))
        .startsWith(FakeUnsubscribeTokens.linkPrefixOf(user));
    for (DigestItem item : h.digestOf(user)) {
      assertThat(item.digestedAt()).isEqualTo(h.clock.instant());
      assertThat(item.digestDeliveryId()).isEqualTo(digest.id());
    }

    h.digestScheduler.runOnce();
    assertThat(h.deliveriesOf(user).stream().filter(d -> d.templateKey().value().equals("digest")))
        .hasSize(1);

    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(1);
    assertThat(h.gateway.last().body()).contains(digest.params().get("unsubscribeUrl"));
    assertThat(h.refreshed(digest).status()).isEqualTo(DeliveryStatus.DELIVERED);
  }

  @Test
  @DisplayName(
      "T-BC15-A14 one digest per recipient: two recipients with items get one delivery each that owns only their items; a recipient without items gets none; an item that arrives later goes into the next digest")
  void digestPerRecipient() {
    JobSeekerId a = h.seeker();
    JobSeekerId b = h.seeker();
    JobSeekerId none = h.seeker();
    JobPostingId job = h.employerJob(h.employer(1), "Tailor");
    h.receiveOk(new MatchGenerated("a1", a, job, 70));
    h.receiveOk(new MatchGenerated("a2", a, job, 71));
    h.receiveOk(new MatchGenerated("b1", b, job, 72));

    h.digestScheduler.runOnce();

    Delivery forA = h.deliveriesOf(h.account(a)).get(0);
    Delivery forB = h.deliveriesOf(h.account(b)).get(0);
    assertThat(h.deliveriesOf(h.account(a))).hasSize(1);
    assertThat(h.deliveriesOf(h.account(b))).hasSize(1);
    assertThat(h.deliveriesOf(h.account(none))).isEmpty();
    assertThat(h.digestOf(h.account(a))).allMatch(i -> forA.id().equals(i.digestDeliveryId()));
    assertThat(h.digestOf(h.account(b))).allMatch(i -> forB.id().equals(i.digestDeliveryId()));

    h.clock.advance(Duration.ofDays(1));
    h.receiveOk(new MatchGenerated("a3", a, job, 73));
    h.digestScheduler.runOnce();

    assertThat(h.deliveriesOf(h.account(a))).hasSize(2);
    assertThat(h.deliveriesOf(h.account(b))).hasSize(1);
    DigestItem latest =
        h.digestOf(h.account(a)).stream()
            .filter(i -> i.params().get("matchScore").equals("73"))
            .findFirst()
            .orElseThrow();
    assertThat(latest.digestDeliveryId()).isNotEqualTo(forA.id());
    assertThat(latest.digestedAt()).isEqualTo(h.clock.instant());
  }

  @Test
  @DisplayName("T-BC15-A14 with no undigested item DigestScheduler.runOnce creates no delivery")
  void emptyDigestRun() {
    h.seeker();

    h.digestScheduler.runOnce();

    assertThat(h.deliveries.size()).isZero();
  }

  // ------------------------------------------------------------------ A15

  @Test
  @DisplayName(
      "T-BC15-A15 AC-BC15-06 a valid unsubscribe token for (S, SAVED_SEARCH_ALERT) turns that email type off and nothing else; the later alert creates the in-app item only; a tampered token is rejected with NOTIFICATION_INVALID_UNSUBSCRIBE_TOKEN and changes nothing")
  void unsubscribe() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    Actor actor = h.actorOf(user);
    JobPostingId job = h.employerJob(h.employer(1), "Nurse");
    String token = h.tokens.issue(user, NotificationType.SAVED_SEARCH_ALERT);

    assertFailure(
        h.bus.send(new Unsubscribe("tok:tampered")),
        Codes.INVALID_UNSUBSCRIBE_TOKEN,
        ErrorKind.VALIDATION);
    assertThat(h.preferences.contains(user)).as("nothing stored by a rejected token").isFalse();

    assertSuccess(h.bus.send(new Unsubscribe(token)));

    PreferencesView view = preferencesOf(actor);
    assertThat(row(view, NotificationType.SAVED_SEARCH_ALERT).emailEnabled()).isFalse();
    assertThat(row(view, NotificationType.SAVED_SEARCH_ALERT).inAppEnabled()).isTrue();
    assertThat(row(view, NotificationType.NEW_MATCH).emailEnabled()).isTrue();
    assertThat(row(view, NotificationType.SEEKER_WELCOME).emailEnabled()).isTrue();

    h.receiveOk(new SavedSearchMatched(s, UUID.randomUUID(), job, "IMMEDIATE"));
    assertThat(h.inApp(user, NotificationType.SAVED_SEARCH_ALERT)).hasSize(1);
    assertThat(h.deliveriesOf(user)).isEmpty();
    assertThat(h.digestOf(user)).isEmpty();

    assertSuccess(h.bus.send(new Unsubscribe(token)));
    assertThat(row(preferencesOf(actor), NotificationType.SAVED_SEARCH_ALERT).emailEnabled())
        .isFalse();
  }

  // ------------------------------------------------------------------ A16

  @Test
  @DisplayName(
      "T-BC15-A16 AC-BC15-02 AC-BC15-09 GetNotificationPreferences lists the 25 types with the policy defaults: exactly the six mandatory types are flagged mandatory, only ACCOUNT_LOCKED_ALERT is essential, the allowed channels follow the policy row, NEW_MATCH defaults to DIGEST")
  void defaultsFollowThePolicy() {
    JobSeekerId s = h.seeker();

    PreferencesView view = preferencesOf(h.actorOf(h.account(s)));

    assertThat(view.types()).hasSize(NotificationType.values().length).hasSize(25);
    assertThat(view.types().stream().map(TypePreferenceView::type).collect(Collectors.toSet()))
        .isEqualTo(EnumSet.allOf(NotificationType.class));
    assertThat(
            view.types().stream()
                .filter(TypePreferenceView::mandatory)
                .map(TypePreferenceView::type)
                .collect(Collectors.toSet()))
        .isEqualTo(Fixtures.MANDATORY)
        .hasSize(6);
    assertThat(
            view.types().stream()
                .filter(TypePreferenceView::essential)
                .map(TypePreferenceView::type)
                .toList())
        .containsExactly(NotificationType.ACCOUNT_LOCKED_ALERT);
    assertThat(row(view, NotificationType.ACCOUNT_LOCKED_ALERT).allowedChannels())
        .isEqualTo(Set.of(Channel.EMAIL, Channel.SMS));
    assertThat(row(view, NotificationType.ACCOUNT_DELETION_COMPLETED).allowedChannels())
        .isEqualTo(Set.of(Channel.EMAIL));
    assertThat(row(view, NotificationType.NEW_MATCH).allowedChannels())
        .isEqualTo(Set.of(Channel.EMAIL, Channel.IN_APP));
    TypePreferenceView newMatch = row(view, NotificationType.NEW_MATCH);
    assertThat(newMatch.emailEnabled()).isTrue();
    assertThat(newMatch.inAppEnabled()).isTrue();
    assertThat(newMatch.emailFrequency()).isEqualTo(EmailFrequency.DIGEST);
    TypePreferenceView locked = row(view, NotificationType.ACCOUNT_LOCKED_ALERT);
    assertThat(locked.emailEnabled()).isTrue();
    assertThat(locked.inAppEnabled()).as("a NOT_ALLOWED channel is never on").isFalse();
    assertThat(view.smsOptIn()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC15-A16 AC-BC15-07 AC-BC15-08 a preference update for two types is stored and shown by GetNotificationPreferences, untouched types keep their defaults, and the next dispatch follows it")
  void updateIsStoredAndApplied() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    Actor actor = h.actorOf(user);
    JobPostingId job = h.employerJob(h.employer(1), "Nurse");

    PreferencesView updated =
        assertSuccess(
            h.bus.send(
                new UpdateNotificationPreferences(
                    actor,
                    Map.of(
                        NotificationType.NEW_MATCH,
                        new TypePreference(true, false, EmailFrequency.IMMEDIATE),
                        NotificationType.SAVED_SEARCH_ALERT,
                        new TypePreference(false, true, EmailFrequency.IMMEDIATE)))));

    PreferencesView read = preferencesOf(actor);
    assertThat(updated).isEqualTo(read);
    assertThat(row(read, NotificationType.NEW_MATCH).inAppEnabled()).isFalse();
    assertThat(row(read, NotificationType.NEW_MATCH).emailFrequency())
        .isEqualTo(EmailFrequency.IMMEDIATE);
    assertThat(row(read, NotificationType.SAVED_SEARCH_ALERT).emailEnabled()).isFalse();
    assertThat(row(read, NotificationType.SEEKER_WELCOME).emailEnabled()).isTrue();
    assertThat(h.locks.lockCount(user)).isPositive();

    h.receiveOk(new MatchGenerated("m", s, job, 80));

    assertThat(h.inApp(user)).as("in-app turned off for NEW_MATCH").isEmpty();
    assertThat(h.deliveriesOf(user, NotificationType.NEW_MATCH, Channel.EMAIL)).hasSize(1);
    assertThat(h.digestOf(user)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC15-A16 AC-BC15-02 enabling IN_APP for ACCOUNT_LOCKED_ALERT (channel NOT_ALLOWED in the policy) is NOTIFICATION_CHANNEL_NOT_ALLOWED (validation) and nothing is stored")
  void channelNotAllowed() {
    JobSeekerId s = h.seeker();
    Actor actor = h.actorOf(h.account(s));

    assertFailure(
        h.bus.send(
            new UpdateNotificationPreferences(
                actor,
                Map.of(
                    NotificationType.ACCOUNT_LOCKED_ALERT,
                    new TypePreference(true, true, EmailFrequency.IMMEDIATE)))),
        Codes.CHANNEL_NOT_ALLOWED,
        ErrorKind.VALIDATION);

    assertThat(row(preferencesOf(actor), NotificationType.ACCOUNT_LOCKED_ALERT).inAppEnabled())
        .isFalse();
  }

  @Test
  @DisplayName(
      "T-BC15-U07 AC-BC15-09 turning a mandatory type off is NOTIFICATION_MANDATORY_NOT_OPTIONAL (validation), for email and for in-app, for each of the six mandatory types that allow the channel, and nothing is stored")
  void mandatoryCannotBeTurnedOff() {
    JobSeekerId s = h.seeker();
    Actor actor = h.actorOf(h.account(s));
    for (NotificationType type :
        List.of(
            NotificationType.ACCOUNT_LOCKED_ALERT,
            NotificationType.ACCOUNT_DELETION_CONFIRMATION,
            NotificationType.ACCOUNT_DELETION_COMPLETED,
            NotificationType.JOB_SUSPENDED,
            NotificationType.EMPLOYER_VERIFICATION_REJECTED,
            NotificationType.EMPLOYER_VERIFICATION_REVOKED)) {
      assertFailure(
          h.bus.send(
              new UpdateNotificationPreferences(
                  actor, Map.of(type, new TypePreference(false, false, EmailFrequency.IMMEDIATE)))),
          Codes.MANDATORY_NOT_OPTIONAL,
          ErrorKind.VALIDATION);
      assertThat(row(preferencesOf(actor), type).emailEnabled()).as("still on: " + type).isTrue();
    }
    assertFailure(
        h.bus.send(
            new UpdateNotificationPreferences(
                actor,
                Map.of(
                    NotificationType.JOB_SUSPENDED,
                    new TypePreference(true, false, EmailFrequency.IMMEDIATE)))),
        Codes.MANDATORY_NOT_OPTIONAL,
        ErrorKind.VALIDATION);
    assertThat(row(preferencesOf(actor), NotificationType.JOB_SUSPENDED).inAppEnabled()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC15-A16 a mandatory type may be sent back with its channels on, and ACCOUNT_LOCKED_ALERT with in-app off (a channel its policy row does not allow)")
  void mandatoryAcceptsUnchangedValues() {
    JobSeekerId s = h.seeker();
    Actor actor = h.actorOf(h.account(s));

    assertSuccess(
        h.bus.send(
            new UpdateNotificationPreferences(
                actor,
                Map.of(
                    NotificationType.JOB_SUSPENDED,
                    new TypePreference(true, true, EmailFrequency.IMMEDIATE),
                    NotificationType.ACCOUNT_LOCKED_ALERT,
                    new TypePreference(true, false, EmailFrequency.IMMEDIATE)))));

    PreferencesView view = preferencesOf(actor);
    assertThat(row(view, NotificationType.JOB_SUSPENDED).emailEnabled()).isTrue();
    assertThat(row(view, NotificationType.ACCOUNT_LOCKED_ALERT).emailEnabled()).isTrue();
  }
}
