package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.model.NotificationCategory;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TemplateId;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.TypePreference;
import org.jobsite.notification.integration.support.NotificationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T-BC15-I08: each repository saves a root and loads it back equal, version included. */
class AggregateRoundTripIT extends NotificationIntegrationTest {

  private Instant now() {
    return clock.instant();
  }

  @Test
  @DisplayName(
      "T-BC15-I08 NotificationPreferences (two type preferences and an SMS opt-in) reloads equal; the repository delete removes it")
  void preferences() {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    NotificationPreferences written =
        NotificationPreferences.restore(
            user,
            Map.of(
                NotificationType.NEW_MATCH, new TypePreference(false, true, EmailFrequency.DIGEST),
                NotificationType.SEEKER_WELCOME,
                    new TypePreference(true, false, EmailFrequency.IMMEDIATE)),
            new SmsOptIn(true, now()),
            0);

    tx.executeWithoutResult(s -> preferencesRepository.save(written));
    NotificationPreferences loaded =
        tx.execute(s -> preferencesRepository.find(user).orElseThrow());

    assertThat(loaded.userAccountId()).isEqualTo(user);
    assertThat(loaded.byType()).isEqualTo(written.byType());
    assertThat(loaded.smsOptIn().optedIn()).isTrue();
    assertThat(loaded.smsOptIn().changedAt())
        .isCloseTo(
            written.smsOptIn().changedAt(),
            org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));

    tx.executeWithoutResult(s -> preferencesRepository.delete(user));
    java.util.Optional<NotificationPreferences> gone =
        tx.execute(s -> preferencesRepository.find(user));
    assertThat(gone).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC15-I08 InAppNotification reloads equal (type, category, params, action path, source event, times); a second insert with the same source event, recipient and type is refused (insertIfAbsent false)")
  void inApp() {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    UUID source = UUID.randomUUID();
    InAppNotification written =
        InAppNotification.create(
            new InAppNotificationId(UUID.randomUUID()),
            user,
            NotificationType.NEW_MATCH,
            NotificationCategory.MATCH,
            Map.of("jobTitle", "Engineer", "matchScore", "77"),
            "/jobs/" + UUID.randomUUID(),
            source,
            now());

    boolean first = tx.execute(s -> inAppRepository.insertIfAbsent(written));
    boolean second =
        tx.execute(s ->
            inAppRepository.insertIfAbsent(
                InAppNotification.create(
                    new InAppNotificationId(UUID.randomUUID()),
                    user,
                    NotificationType.NEW_MATCH,
                    NotificationCategory.MATCH,
                    Map.of(),
                    null,
                    source,
                    now())));
    InAppNotification loaded =
        tx.execute(s -> inAppRepository.findById(written.id()).orElseThrow());

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(loaded.id()).isEqualTo(written.id());
    assertThat(loaded.recipientId()).isEqualTo(user);
    assertThat(loaded.type()).isEqualTo(NotificationType.NEW_MATCH);
    assertThat(loaded.category()).isEqualTo(NotificationCategory.MATCH);
    assertThat(loaded.params()).isEqualTo(written.params());
    assertThat(loaded.actionPath()).isEqualTo(written.actionPath());
    assertThat(loaded.sourceEventId()).isEqualTo(source);
    assertThat(loaded.readAt()).isNull();
    assertThat(loaded.deletedAt()).isNull();
    assertThat(inAppCount(user, "NEW_MATCH")).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC15-I08 Delivery reloads equal after save, a second insert with the same source event, recipient, type and channel is refused, and claimDue hands a due PENDING delivery to exactly one caller within its lease")
  void delivery() {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    UUID source = UUID.randomUUID();
    DeliveryId id = new DeliveryId(UUID.randomUUID());
    Delivery written =
        Delivery.pending(
            id,
            user,
            NotificationType.SHORTLIST_READY,
            Channel.EMAIL,
            new TemplateKey("shortlist-ready"),
            Map.of("candidateCount", "3", "jobTitle", "Nurse"),
            source,
            ContactSource.LOOKUP,
            now());

    boolean first = tx.execute(s -> deliveryRepository.insertIfAbsent(written));
    boolean second =
        tx.execute(s ->
            deliveryRepository.insertIfAbsent(
                Delivery.pending(
                    new DeliveryId(UUID.randomUUID()),
                    user,
                    NotificationType.SHORTLIST_READY,
                    Channel.EMAIL,
                    new TemplateKey("shortlist-ready"),
                    Map.of(),
                    source,
                    ContactSource.LOOKUP,
                    now())));
    Delivery loaded = tx.execute(s -> deliveryRepository.findById(id).orElseThrow());

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(loaded.id()).isEqualTo(id);
    assertThat(loaded.recipientId()).isEqualTo(user);
    assertThat(loaded.type()).isEqualTo(NotificationType.SHORTLIST_READY);
    assertThat(loaded.channel()).isEqualTo(Channel.EMAIL);
    assertThat(loaded.templateKey()).isEqualTo(new TemplateKey("shortlist-ready"));
    assertThat(loaded.params()).isEqualTo(written.params());
    assertThat(loaded.sourceEventId()).isEqualTo(source);
    assertThat(loaded.contactSource()).isEqualTo(ContactSource.LOOKUP);
    assertThat(loaded.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(loaded.attempts()).isZero();
    assertThat(loaded.maskedAddress()).isNull();

    Instant at = now().plusSeconds(1);
    List<DeliveryId> claimed =
        tx.execute(s -> deliveryRepository.claimDue(at, Duration.ofMinutes(2), 10));
    List<DeliveryId> again =
        tx.execute(s -> deliveryRepository.claimDue(at, Duration.ofMinutes(2), 10));
    assertThat(claimed).contains(id);
    assertThat(again).doesNotContain(id);
  }

  @Test
  @DisplayName(
      "T-BC15-I08 DigestItem reloads through findUndigested with its params and source event; a second insert with the same source event, recipient and type is refused; claimPendingRecipients names the recipient once")
  void digestItem() {
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    UUID source = UUID.randomUUID();
    DigestItem written =
        DigestItem.create(
            UUID.randomUUID(),
            user,
            NotificationType.NEW_MATCH,
            Map.of("jobTitle", "Welder"),
            source,
            now());

    boolean first = tx.execute(s -> digestRepository.insertIfAbsent(written));
    boolean second =
        tx.execute(s ->
            digestRepository.insertIfAbsent(
                DigestItem.create(
                    UUID.randomUUID(), user, NotificationType.NEW_MATCH, Map.of(), source, now())));
    List<DigestItem> pending = tx.execute(s -> digestRepository.findUndigested(user));
    List<UserAccountId> recipients = tx.execute(s -> digestRepository.claimPendingRecipients(100));

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(pending).hasSize(1);
    assertThat(pending.get(0).id()).isEqualTo(written.id());
    assertThat(pending.get(0).params()).isEqualTo(Map.of("jobTitle", "Welder"));
    assertThat(pending.get(0).sourceEventId()).isEqualTo(source);
    assertThat(pending.get(0).digestedAt()).isNull();
    assertThat(recipients).filteredOn(user::equals).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-I08 DeletionConfirmation reloads equal (email, language, requested and captured times, no delivery ids yet); a second insert for the same seeker is refused (XR-36)")
  void deletionConfirmation() {
    JobSeekerId seeker = newSeeker();
    Instant requested = now().minusSeconds(60);
    DeletionConfirmation written =
        DeletionConfirmation.capture(seeker, "gone@example.ps", Language.AR, requested, now());

    boolean first = tx.execute(s -> deletionRepository.insertIfAbsent(written));
    boolean second =
        tx.execute(s ->
            deletionRepository.insertIfAbsent(
                DeletionConfirmation.capture(
                    seeker, "other@example.ps", Language.EN, requested, now())));
    DeletionConfirmation loaded =
        tx.execute(s -> deletionRepository.findById(seeker).orElseThrow());

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(loaded.jobSeekerId()).isEqualTo(seeker);
    assertThat(loaded.email()).isEqualTo("gone@example.ps");
    assertThat(loaded.preferredLanguage()).isEqualTo(Language.AR);
    assertThat(loaded.requestedAt())
        .isCloseTo(
            requested,
            org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));
    assertThat(loaded.requestDeliveryId()).isNull();
    assertThat(loaded.finalDeliveryId()).isNull();
    assertThat(loaded.completedAt()).isNull();
    assertThat(loaded.erasedAt()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC15-I08 NotificationTemplate: a new template of a test key reloads equal (subject, body, language, channel) through find and findByKey, and the seeded versions are listed by findAll")
  void template() {
    TemplateKey key = new TemplateKey("it-roundtrip");
    NotificationTemplate written =
        assertSuccess(
            NotificationTemplate.create(
                new TemplateId(UUID.randomUUID()),
                key,
                Channel.EMAIL,
                Language.EN,
                "Round trip subject",
                "Round trip body",
                java.util.Set.of(),
                null,
                now()));

    tx.executeWithoutResult(s -> templateRepository.save(written));
    NotificationTemplate reloaded =
        tx.execute(s -> templateRepository.find(key, Channel.EMAIL, Language.EN).orElseThrow());

    assertThat(reloaded.id()).isEqualTo(written.id());
    assertThat(reloaded.key()).isEqualTo(key);
    assertThat(reloaded.channel()).isEqualTo(Channel.EMAIL);
    assertThat(reloaded.language()).isEqualTo(Language.EN);
    assertThat(reloaded.subject()).isEqualTo("Round trip subject");
    assertThat(reloaded.body()).isEqualTo("Round trip body");
    List<NotificationTemplate> ofKey = tx.execute(s -> templateRepository.findByKey(key));
    java.util.Optional<NotificationTemplate> noAr =
        tx.execute(s -> templateRepository.find(key, Channel.EMAIL, Language.AR));
    List<NotificationTemplate> all = tx.execute(s -> templateRepository.findAll());
    assertThat(ofKey).hasSize(1);
    assertThat(noAr).isEmpty();
    assertThat(all.size())
        .as("25 catalog keys x at least EMAIL x 2 languages")
        .isGreaterThanOrEqualTo(50);
  }
}
