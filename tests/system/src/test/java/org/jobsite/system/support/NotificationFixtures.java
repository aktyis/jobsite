package org.jobsite.system.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.lang.reflect.Field;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.jobsite.notification.domain.port.NotificationGateway;
import org.jobsite.notification.infrastructure.adapter.GuardedNotificationGateway;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * Helpers of the BC-15 system tests (wave 7): delivery and in-app rows by recipient, and a scripted
 * seam in front of the real logging stub gateway. The host has no delivery-gateway test bean (the
 * locked {@code SystemTestConfiguration} is not changed), so {@link #gateway()} replaces the {@code
 * delegate} of the real {@link GuardedNotificationGateway} once, by reflection (per test, restored
 * afterwards): the guard, the timeout and the worker stay real, and a recipient with no script
 * still reaches the real stub. Scripts are keyed by recipient id, so tests of other recipients are
 * never affected.
 */
public abstract class NotificationFixtures extends JobPostingFixtures {

  @Autowired private NotificationGateway notificationGateway;

  /** Per test instance: the original delegate under the guard and the seam that replaced it. */
  private NotificationGateway originalDelegate;

  private ScriptedGateway installed;

  /** The scripted seam in front of the stub gateway, installed for the running test only. */
  protected ScriptedGateway gateway() {
    if (installed == null) {
      assertThat(notificationGateway).isInstanceOf(GuardedNotificationGateway.class);
      try {
        Field delegate = GuardedNotificationGateway.class.getDeclaredField("delegate");
        delegate.setAccessible(true);
        originalDelegate = (NotificationGateway) delegate.get(notificationGateway);
        assertThat(originalDelegate.getClass().getSimpleName())
            .as("the only gateway of Phase 1")
            .isEqualTo("LoggingStubNotificationGateway");
        installed = new ScriptedGateway(originalDelegate);
        delegate.set(notificationGateway, installed);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      }
    }
    return installed;
  }

  /** Puts the real stub back under the guard, so the seam never outlives its test. */
  @AfterEach
  void restoreGateway() throws ReflectiveOperationException {
    if (installed != null) {
      Field delegate = GuardedNotificationGateway.class.getDeclaredField("delegate");
      delegate.setAccessible(true);
      delegate.set(notificationGateway, originalDelegate);
      installed = null;
      originalDelegate = null;
    }
  }

  /** How a scripted recipient's messages are answered. */
  public enum Mode {
    RECORD,
    UNAVAILABLE,
    HANG
  }

  /** Gateway that answers per recipient and otherwise delegates to the real stub. */
  public static final class ScriptedGateway implements NotificationGateway {

    private final NotificationGateway stub;
    private final Map<UUID, Mode> modes = new ConcurrentHashMap<>();
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final CountDownLatch never = new CountDownLatch(1);

    ScriptedGateway(NotificationGateway stub) {
      this.stub = stub;
    }

    public void script(UUID recipient, Mode mode) {
      modes.put(recipient, mode);
    }

    public void clear(UUID recipient) {
      modes.remove(recipient);
    }

    /** Thread names that called the provider for {@code recipient}. */
    public List<String> callThreads(UUID recipient) {
      return calls.stream()
          .filter(c -> c.startsWith(recipient + "|"))
          .map(c -> c.substring(c.indexOf('|') + 1))
          .toList();
    }

    @Override
    public Result<DeliveryReceipt> send(OutboundMessage message) {
      UUID recipient = message.recipientId().value();
      Mode mode = modes.get(recipient);
      if (mode != null) {
        calls.add(recipient + "|" + Thread.currentThread().getName());
      }
      if (mode == Mode.UNAVAILABLE) {
        return Result.failure(Error.unavailable("SYSTEM_TEST_PROVIDER_DOWN", "scripted outage"));
      }
      if (mode == Mode.HANG) {
        try {
          // never released: the guard's cancel(true) interrupts the call after its timeout
          never.await(5, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
        return Result.failure(Error.unavailable("SYSTEM_TEST_PROVIDER_HUNG", "scripted hang"));
      }
      return stub.send(message);
    }
  }

  // ---------------------------------------------------------------- rows

  protected List<Map<String, Object>> deliveries(UUID recipient, String type) {
    return rows(
        "SELECT id, channel, status, attempts, masked_address, last_error_code, contact_source,"
            + " params::text AS params, source_event_id FROM notification.delivery"
            + " WHERE recipient_id = ? AND notification_type = ? ORDER BY channel, created_at",
        recipient,
        type);
  }

  /**
   * The only delivery of the type; an AssertionError (retried by Awaitility) while it is missing.
   */
  protected Map<String, Object> firstDelivery(UUID recipient, String type) {
    List<Map<String, Object>> all = deliveries(recipient, type);
    assertThat(all).as("deliveries of %s for %s", type, recipient).isNotEmpty();
    return all.get(0);
  }

  protected String deliveryStatus(UUID recipient, String type, String channel) {
    List<String> s =
        jdbc.sql(
                "SELECT status FROM notification.delivery WHERE recipient_id = :r"
                    + " AND notification_type = :t AND channel = :c")
            .param("r", recipient)
            .param("t", type)
            .param("c", channel)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
  }

  protected void awaitDelivered(UUID recipient, String type, String channel) {
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(deliveryStatus(recipient, type, channel))
                .as("%s %s of %s", type, channel, recipient)
                .isEqualTo("DELIVERED"));
  }

  protected long inAppCount(UUID recipient, String type) {
    return count(
        "SELECT count(*) FROM notification.in_app_notification WHERE recipient_id = ?"
            + " AND notification_type = ?",
        recipient,
        type);
  }

  protected void awaitInApp(UUID recipient, String type) {
    await(Duration.ofSeconds(30)).until(() -> inAppCount(recipient, type) == 1);
  }

  /** Every notification row of the user in any table (zero after a purge). */
  protected long notificationRows(UUID user) {
    return count(
            "SELECT count(*) FROM notification.in_app_notification WHERE recipient_id = ?", user)
        + count("SELECT count(*) FROM notification.digest_item WHERE recipient_id = ?", user)
        + count(
            "SELECT count(*) FROM notification.notification_preference WHERE user_account_id = ?",
            user)
        + count(
            "SELECT count(*) FROM notification.notification_preferences WHERE user_account_id = ?",
            user);
  }

  /** The #8 handled by BC-15 is PROCESSED for every notification inbox row of the event. */
  protected String notificationInbox(UUID eventId, String handler) {
    return inboxStatus("notification", eventId, handler);
  }

  protected void assertNoBadNotificationInboxRows() {
    assertThat(
            count(
                "SELECT count(*) FROM notification.inbox WHERE status IN"
                    + " ('REJECTED','FAILED','DEAD')"))
        .as("notification inbox rows REJECTED/FAILED/DEAD")
        .isZero();
  }

  // ---------------------------------------------------------------- accounts and jobs

  /**
   * Marks the account's e-mail verified. The IAM verification token goes to the (logging) message
   * sender and cannot be read in a system test, so the fixture sets the flag the real POST
   * /email-verifications would set; without it every e-mail is SKIPPED EMAIL_NOT_VERIFIED.
   */
  protected void verifyEmail(UUID user) {
    int n =
        jdbc.sql(
                "UPDATE identity_access.user_account SET email_verified = true"
                    + " WHERE user_account_id = :u")
            .param("u", user)
            .update();
    assertThat(n).as("account %s", user).isOne();
  }

  /** An active seeker whose e-mail is verified, so BC-15 can mail it. */
  protected Login givenMailableSeeker() {
    Login seeker = givenActiveSeeker();
    verifyEmail(seeker.id().value());
    return seeker;
  }

  /** An active employer whose owner's e-mail is verified. */
  protected Employer givenMailableEmployer() throws IOException {
    Employer employer = givenActiveEmployer();
    verifyEmail(employer.owner());
    return employer;
  }

  /** A recruiter account added to {@code employer} as a member. */
  protected Login givenRecruiterOf(Employer employer) {
    String email = "ntf-rec-" + UUID.randomUUID() + "@example.ps";
    String mobile = nextMobile();
    var created =
        identityProvider.createUserAccount(
            new org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest(
                org.jobsite.identityaccess.contracts.events.AccountType.EMPLOYER,
                org.jobsite.buildingblocks.sharedkernel.Role.EMPLOYER_RECRUITER,
                email,
                mobile,
                PASSWORD.toCharArray(),
                org.jobsite.buildingblocks.sharedkernel.Language.EN));
    assertThat(created.isSuccess()).as("create recruiter account").isTrue();
    activate(mobile);
    var id = created.value();
    await(Duration.ofSeconds(20)).until(() -> "ACTIVE".equals(accountStatus(id)));
    verifyEmail(id.value());
    ResponseEntity<String> added =
        postJson(
            "/api/v1/employers/" + employer.employerId() + "/members",
            Map.of("userAccountId", id.value(), "role", "RECRUITER"),
            employer.stub());
    assertThat(added.getStatusCode().value()).as(added.getBody()).isEqualTo(201);
    return new Login(id, email, mobile);
  }

  protected static String header(Login user, String role) {
    return user.id().value() + ";roles=" + role;
  }

  protected JsonNode page(ResponseEntity<String> response) throws IOException {
    assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
    return body(response);
  }

  protected static Set<String> texts(JsonNode array, String field) {
    java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
    array.forEach(n -> out.add(n.path(field).asText()));
    return out;
  }
}
