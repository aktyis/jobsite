package org.jobsite.notification.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.Test;

/** Delivery lifecycle: PENDING to SENT / DELIVERED / FAILED / SKIPPED, attempts and guards. */
class DeliveryTest {

  private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
  private static final Instant T1 = T0.plusSeconds(60);

  private static Delivery pending(Channel channel) {
    return Delivery.pending(
        new DeliveryId(UUID.randomUUID()),
        new UserAccountId(UUID.randomUUID()),
        NotificationType.ACCOUNT_LOCKED_ALERT,
        channel,
        new TemplateKey("account-locked"),
        Map.of("a", "b"),
        UUID.randomUUID(),
        ContactSource.LOOKUP,
        T0);
  }

  @Test
  void newDeliveryIsPendingAndDueNow() {
    Delivery d = pending(Channel.EMAIL);
    assertThat(d.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(d.attempts()).isZero();
    assertThat(d.nextAttemptAt()).isEqualTo(T0);
    assertThat(d.createdAt()).isEqualTo(T0);
    assertThat(d.isFinal()).isFalse();
    assertThat(d.version()).isZero();
    assertThat(d.finalAt()).isNull();
    assertThat(d.sentAt()).isNull();
  }

  @Test
  void inAppIsNotADelivery() {
    assertThatThrownBy(() -> pending(Channel.IN_APP)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void leaseMovesTheNextAttempt() {
    Delivery d = pending(Channel.EMAIL);
    d.leaseUntil(T1);
    assertThat(d.nextAttemptAt()).isEqualTo(T1);
    assertThat(d.status()).isEqualTo(DeliveryStatus.PENDING);
  }

  @Test
  void sentCountsTheAttemptAndKeepsTheDeliveryOpen() {
    Delivery d = pending(Channel.EMAIL);
    d.markSent(T1, "a***@b***.com", "p-1");
    assertThat(d.status()).isEqualTo(DeliveryStatus.SENT);
    assertThat(d.attempts()).isEqualTo(1);
    assertThat(d.sentAt()).isEqualTo(T1);
    assertThat(d.finalAt()).isNull();
    assertThat(d.nextAttemptAt()).isNull();
    assertThat(d.maskedAddress()).isEqualTo("a***@b***.com");
    assertThat(d.providerMessageId()).isEqualTo("p-1");
    assertThat(d.lastErrorCode()).isNull();
    assertThat(d.isFinal()).isTrue();
  }

  @Test
  void deliveredFromPendingCountsOneAttempt() {
    Delivery d = pending(Channel.SMS);
    d.markDelivered(T1, "+96650*****12", "p-2");
    assertThat(d.status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(d.attempts()).isEqualTo(1);
    assertThat(d.sentAt()).isEqualTo(T1);
    assertThat(d.finalAt()).isEqualTo(T1);
    assertThat(d.nextAttemptAt()).isNull();
    assertThat(d.providerMessageId()).isEqualTo("p-2");
    assertThat(d.maskedAddress()).isEqualTo("+96650*****12");
  }

  @Test
  void deliveredAfterSentKeepsAttemptsAndSentAt() {
    Delivery d = pending(Channel.EMAIL);
    d.markSent(T0, "m", "p-1");
    d.markDelivered(T1, null, null);
    assertThat(d.attempts()).isEqualTo(1);
    assertThat(d.sentAt()).isEqualTo(T0);
    assertThat(d.finalAt()).isEqualTo(T1);
    assertThat(d.maskedAddress()).isEqualTo("m");
    assertThat(d.providerMessageId()).isEqualTo("p-1");
  }

  @Test
  void aFinalDeliveryCannotBeDeliveredAgain() {
    Delivery d = pending(Channel.EMAIL);
    d.markFailed("X", T1, null);
    assertThatThrownBy(() -> d.markDelivered(T1, null, null))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void retryLaterKeepsPendingAndCountsTheAttempt() {
    Delivery d = pending(Channel.EMAIL);
    d.retryLater("GATEWAY_UNAVAILABLE", T1, "mask");
    assertThat(d.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(d.attempts()).isEqualTo(1);
    assertThat(d.lastErrorCode()).isEqualTo("GATEWAY_UNAVAILABLE");
    assertThat(d.nextAttemptAt()).isEqualTo(T1);
    assertThat(d.maskedAddress()).isEqualTo("mask");
    d.retryLater("OTHER", T1.plusSeconds(1), null);
    assertThat(d.maskedAddress()).isEqualTo("mask");
    assertThat(d.attempts()).isEqualTo(2);
    assertThatThrownBy(() -> d.retryLater("X", null, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void failedIsFinalWithErrorCode() {
    Delivery d = pending(Channel.EMAIL);
    d.markFailed("ADDRESS_REJECTED", T1, "mask");
    assertThat(d.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(d.attempts()).isEqualTo(1);
    assertThat(d.finalAt()).isEqualTo(T1);
    assertThat(d.nextAttemptAt()).isNull();
    assertThat(d.lastErrorCode()).isEqualTo("ADDRESS_REJECTED");
    assertThat(d.maskedAddress()).isEqualTo("mask");
    assertThat(d.isFinal()).isTrue();
  }

  @Test
  void skippedIsFinalWithoutAttempt() {
    Delivery d = pending(Channel.EMAIL);
    d.markSkipped("NO_CONTACT", T1);
    assertThat(d.status()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(d.attempts()).isZero();
    assertThat(d.finalAt()).isEqualTo(T1);
    assertThat(d.nextAttemptAt()).isNull();
    assertThat(d.lastErrorCode()).isEqualTo("NO_CONTACT");
  }

  @Test
  void onlyPendingDeliveriesAcceptTransitions() {
    Delivery d = pending(Channel.EMAIL);
    d.markSkipped("NO_CONTACT", T1);
    assertThatThrownBy(() -> d.leaseUntil(T1)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> d.markSent(T1, null, null)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> d.retryLater("X", T1, null)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> d.markFailed("X", T1, null)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> d.markSkipped("X", T1)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void anonymiseDropsAddressAndParams() {
    Delivery d = pending(Channel.EMAIL);
    d.markSent(T1, "mask", "p");
    d.anonymise();
    assertThat(d.maskedAddress()).isNull();
    assertThat(d.params()).isEmpty();
  }

  @Test
  void restoreKeepsEveryField() {
    UUID src = UUID.randomUUID();
    Delivery d =
        Delivery.restore(
            new DeliveryId(UUID.randomUUID()),
            new UserAccountId(UUID.randomUUID()),
            NotificationType.NEW_MATCH,
            Channel.EMAIL,
            new TemplateKey("new-match"),
            Map.of("k", "v"),
            src,
            ContactSource.LOOKUP,
            DeliveryStatus.SENT,
            3,
            T1,
            "m",
            "E",
            "pid",
            T0,
            T1,
            T1,
            7);
    assertThat(d.attempts()).isEqualTo(3);
    assertThat(d.version()).isEqualTo(7);
    assertThat(d.sourceEventId()).isEqualTo(src);
    assertThat(d.contactSource()).isEqualTo(ContactSource.LOOKUP);
    assertThat(d.type()).isEqualTo(NotificationType.NEW_MATCH);
    assertThat(d.templateKey().value()).isEqualTo("new-match");
    assertThat(d.params()).containsEntry("k", "v");
    assertThat(d.channel()).isEqualTo(Channel.EMAIL);
    assertThat(d.recipientId()).isNotNull();
    assertThat(d.sentAt()).isEqualTo(T1);
    assertThat(d.finalAt()).isEqualTo(T1);
  }
}
