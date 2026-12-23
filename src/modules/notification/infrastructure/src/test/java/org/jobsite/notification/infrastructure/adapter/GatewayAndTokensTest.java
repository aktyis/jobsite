package org.jobsite.notification.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.model.ReceiptStatus;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.port.NotificationGateway;
import org.junit.jupiter.api.Test;

class GatewayAndTokensTest {

  private static OutboundMessage message() {
    return new OutboundMessage(
        new DeliveryId(UUID.randomUUID()),
        new UserAccountId(UUID.randomUUID()),
        new TemplateKey("account-locked"),
        Channel.EMAIL,
        "secret@example.com",
        Language.EN,
        "subject",
        "body",
        "JobSite");
  }

  @Test
  void stubAcceptsEverything() {
    var result = new LoggingStubNotificationGateway().send(message());
    assertThat(result.value().status()).isEqualTo(ReceiptStatus.DELIVERED);
    assertThat(result.value().providerMessageId()).startsWith("stub-");
  }

  @Test
  void guardPassesResultsThrough() {
    DeliveryReceipt receipt = new DeliveryReceipt("p", ReceiptStatus.SENT);
    var ok = new GuardedNotificationGateway(m -> Result.success(receipt), Duration.ofSeconds(1));
    assertThat(ok.send(message()).value()).isEqualTo(receipt);
    Error rejected = Error.validation("ADDRESS_REJECTED", "no");
    var failing =
        new GuardedNotificationGateway(m -> Result.failure(rejected), Duration.ofSeconds(1));
    assertThat(failing.send(message()).error()).isEqualTo(rejected);
  }

  @Test
  void guardTurnsExceptionsNullsAndTimeoutsIntoUnavailable() {
    NotificationGateway throwing =
        m -> {
          throw new IllegalStateException("boom secret@example.com");
        };
    var r1 = new GuardedNotificationGateway(throwing, Duration.ofSeconds(1)).send(message());
    assertThat(r1.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(r1.error().message()).doesNotContain("secret");
    var r2 = new GuardedNotificationGateway(m -> null, Duration.ofSeconds(1)).send(message());
    assertThat(r2.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    NotificationGateway slow =
        m -> {
          try {
            Thread.sleep(5_000);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          return Result.success(new DeliveryReceipt("late", ReceiptStatus.SENT));
        };
    long start = System.nanoTime();
    var r3 = new GuardedNotificationGateway(slow, Duration.ofMillis(100)).send(message());
    assertThat(r3.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
  }

  @Test
  void guardIsBoundedAndStopsOnDestroy() throws Exception {
    java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
    NotificationGateway blocking =
        m -> {
          try {
            release.await();
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          return Result.success(new DeliveryReceipt("p", ReceiptStatus.SENT));
        };
    var guard = new GuardedNotificationGateway(blocking, Duration.ofMillis(1500));
    var pool =
        java.util.concurrent.Executors.newFixedThreadPool(
            GuardedNotificationGateway.MAX_CONCURRENT_CALLS + 4);
    java.util.List<java.util.concurrent.Future<Result<DeliveryReceipt>>> calls =
        new java.util.ArrayList<>();
    for (int i = 0; i < GuardedNotificationGateway.MAX_CONCURRENT_CALLS + 4; i++) {
      calls.add(pool.submit(() -> guard.send(message())));
    }
    long unavailable = 0;
    for (var f : calls) {
      if (f.get().isFailure()) {
        unavailable++;
      }
    }
    assertThat(unavailable).isEqualTo(GuardedNotificationGateway.MAX_CONCURRENT_CALLS + 4);
    release.countDown();
    pool.shutdownNow();
    guard.destroy();
    assertThat(guard.send(message()).error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  @Test
  void tokensRoundTripAndRejectTampering() {
    var tokens = new HmacUnsubscribeTokens("s3cret", "https://x.example/");
    UserAccountId user = new UserAccountId(UUID.randomUUID());
    String token = tokens.issue(user, NotificationType.NEW_MATCH);
    var claim = tokens.verify(token).orElseThrow();
    assertThat(claim.userAccountId()).isEqualTo(user);
    assertThat(claim.type()).isEqualTo(NotificationType.NEW_MATCH);
    assertThat(tokens.urlFor(token)).isEqualTo("https://x.example/unsubscribe?token=" + token);

    String[] parts = token.split("\\.", -1);
    assertThat(tokens.verify(parts[0] + "." + parts[1].substring(1) + "A")).isEmpty();
    assertThat(tokens.verify(parts[0] + "X." + parts[1])).isEmpty();
    assertThat(new HmacUnsubscribeTokens("other", "u").verify(token)).isEmpty();
    assertThat(tokens.verify(null)).isEmpty();
    assertThat(tokens.verify("")).isEmpty();
    assertThat(tokens.verify("nodot")).isEmpty();
    assertThat(tokens.verify(".sig")).isEmpty();
    assertThat(tokens.verify("payload.")).isEmpty();
    assertThat(tokens.verify(token + ".extra")).isEmpty();
    assertThat(tokens.verify("!!!.???")).isEmpty();
  }

  @Test
  void blankSecretIsRefused() {
    assertThatThrownBy(() -> new HmacUnsubscribeTokens(" ", "u"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
