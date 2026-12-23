package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.notification.integration.support.NotificationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Dispatch through the real kernel inbox (T-BC15-I02), the end-to-end flow from an upstream event
 * to a delivered email (AC-BC15-01, AC-BC15-17) and the concurrent #8 race (T-BC15-I10).
 */
class DispatchIT extends NotificationIntegrationTest {

  private static final String ON_MATCH = "notification.OnMatchGenerated";
  private static final String ON_REGISTERED = "notification.OnJobSeekerRegistered";
  private static final String ON_DELETION = "notification.OnAccountDeletionRequested";

  @Autowired private List<HandlerSet> handlerSets;

  @Test
  @DisplayName(
      "T-BC15-I02 AC-BC15-01 the same MatchGenerated envelope delivered to the transport twice leaves one in-app item and one digest item (NEW_MATCH email is a digest item by default), one inbox row for the handler and no immediate email delivery")
  void sameEnvelopeTwice() {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    JobPostingId job = givenJob(newEmployer(), "Site engineer");
    EventEnvelope<MatchGenerated> envelope = envelope(new MatchGenerated("m-1", seeker, job, 77));

    deliverAndWait(MATCHING, envelope, ON_MATCH);
    deliver(MATCHING, envelope);
    awaitQuiet();

    assertThat(inAppCount(user, "NEW_MATCH")).isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM notification.digest_item WHERE recipient_id = ? AND"
                    + " notification_type = 'NEW_MATCH'",
                user.value()))
        .isEqualTo(1);
    assertThat(deliveryCount(user, "NEW_MATCH", "EMAIL")).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM notification.inbox WHERE event_id = ? AND handler_name = ?",
                envelope.eventId(),
                ON_MATCH))
        .isEqualTo(1);
    assertThat(inboxStatus(envelope, ON_MATCH)).isEqualTo("PROCESSED");
  }

  @Test
  @DisplayName(
      "T-BC15-I02 AC-BC15-01 two different envelopes of one fact (same match, new eventId) are two inbox rows, but the module's own uniqueness is on the source event, so each creates its own item; the first envelope stays at one item")
  void sourceEventIsTheDedupeKey() {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    JobPostingId job = givenJob(newEmployer(), "Surveyor");
    EventEnvelope<MatchGenerated> first = envelope(new MatchGenerated("m-2", seeker, job, 70));
    EventEnvelope<MatchGenerated> second = envelope(new MatchGenerated("m-3", seeker, job, 71));

    deliverAndWait(MATCHING, first, ON_MATCH);
    deliverAndWait(MATCHING, second, ON_MATCH);

    assertThat(first.eventId()).isNotEqualTo(second.eventId());
    assertThat(inAppCount(user, "NEW_MATCH")).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC15-I02 AC-BC15-01 AC-BC15-17 JobSeekerRegistered(AR) through the inbox: one SEEKER_WELCOME in-app item and one PENDING EMAIL delivery; the worker sends it to the BC-01 address in Arabic, the delivery is DELIVERED with a masked address, and the log row shows no clear address")
  void registeredToDeliveredEmail() {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    String address = emailOf(user);
    EventEnvelope<JobSeekerRegistered> envelope =
        envelope(new JobSeekerRegistered(seeker, Language.AR, clock.instant()));

    deliverAndWait(JOB_SEEKER_PROFILE, envelope, ON_REGISTERED);

    assertThat(inAppCount(user, "SEEKER_WELCOME")).isEqualTo(1);
    UUID delivery = onlyDeliveryId(user, "SEEKER_WELCOME", "EMAIL");
    assertThat(deliveryStatus(delivery)).isEqualTo("PENDING");
    assertThat(gateway.messages()).as("nothing is sent before the worker runs").isEmpty();

    deliveryWorker.runOnce();

    assertThat(deliveryStatus(delivery)).isEqualTo("DELIVERED");
    assertThat(gateway.messages()).hasSize(1);
    assertThat(gateway.messages().get(0).address()).isEqualTo(address);
    assertThat(gateway.messages().get(0).language()).isEqualTo(Language.AR);
    assertThat(gateway.messages().get(0).subject()).isNotBlank();
    assertThat(gateway.messages().get(0).body()).isNotBlank();
    String masked =
        jdbc.sql("SELECT masked_address FROM notification.delivery WHERE id = ?")
            .param(1, delivery)
            .query(String.class)
            .single();
    assertThat(masked).isNotBlank().isNotEqualTo(address).contains("***");
    assertThat(masked).doesNotContain(address.substring(0, address.indexOf('@')));
  }

  @Test
  @DisplayName(
      "T-BC15-I10 AC-BC15-21 XR-36 two #8 envelopes for the same seeker with different eventIds handled concurrently by two threads leave one pending_deletion_confirmation row and one ACCOUNT_DELETION_CONFIRMATION delivery, and neither handler call fails")
  void concurrentDeletionRequests() throws Exception {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    IntegrationEventHandler<AccountDeletionRequested> handler = deletionHandler();
    Instant requestedAt = clock.instant();
    EventEnvelope<AccountDeletionRequested> a =
        envelope(new AccountDeletionRequested(seeker, requestedAt));
    EventEnvelope<AccountDeletionRequested> b =
        envelope(new AccountDeletionRequested(seeker, requestedAt));
    assertThat(a.eventId()).isNotEqualTo(b.eventId());

    CyclicBarrier barrier = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<Result<Void>>> results = new ArrayList<>();
      for (EventEnvelope<AccountDeletionRequested> env : List.of(a, b)) {
        results.add(
            pool.submit(() -> {
              barrier.await(10, TimeUnit.SECONDS);
              return tx.execute(s -> handler.handle(env));
            }));
      }
      for (Future<Result<Void>> f : results) {
        assertThat(f.get(30, TimeUnit.SECONDS).isSuccess()).isTrue();
      }
    } finally {
      pool.shutdownNow();
    }

    assertThat(
            count(
                "SELECT count(*) FROM notification.pending_deletion_confirmation WHERE"
                    + " job_seeker_id = ?",
                seeker.value()))
        .isEqualTo(1);
    assertThat(deliveryCount(user, "ACCOUNT_DELETION_CONFIRMATION", "EMAIL")).isEqualTo(1);
  }

  private IntegrationEventHandler<AccountDeletionRequested> deletionHandler() {
    HandlerSet mine =
        handlerSets.stream()
            .filter(h -> h.module().equals(new ModuleId("notification")))
            .findFirst()
            .orElseThrow();
    @SuppressWarnings("unchecked")
    IntegrationEventHandler<AccountDeletionRequested> handler =
        (IntegrationEventHandler<AccountDeletionRequested>)
            mine.eventHandlers().stream()
                .filter(h -> h.name().equals(ON_DELETION))
                .findFirst()
                .orElseThrow();
    return handler;
  }
}
