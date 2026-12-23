package org.jobsite.notification.application.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.application.command.NotificationSettings;
import org.jobsite.notification.application.command.RecordDeliveryFailure;
import org.jobsite.notification.application.command.SendDelivery;
import org.jobsite.notification.application.command.SendDigest;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.repository.DeliveryRepository;
import org.jobsite.notification.domain.repository.DigestItemRepository;
import org.junit.jupiter.api.Test;

class ProcessesTest {

  private static final IdGenerator IDS = UUID::randomUUID;
  private static final Clock CLOCK = Clock.systemUTC().withZone(ZoneOffset.UTC);

  private static NotificationSettings settings(int digestBatch, int maxBatches) {
    return new NotificationSettings(
        20, 5, 30, 50, Duration.ofMinutes(15), digestBatch, maxBatches, "JobSite", Language.AR);
  }

  /** Records every command; {@code answer} decides the result or throws. */
  private static final class FakeBus implements CommandBus {
    final List<Command<?>> sent = new ArrayList<>();
    Function<Command<?>, Result<?>> answer = c -> Result.success();

    @Override
    @SuppressWarnings("unchecked")
    public <R> Result<R> send(Command<R> command) {
      sent.add(command);
      return (Result<R>) answer.apply(command);
    }

    @Override
    public <R> Result<R> send(Command<R> command, MessageContext context) {
      return send(command);
    }

    long count(Class<?> type) {
      return sent.stream().filter(type::isInstance).count();
    }
  }

  @Test
  void workerSendsEachClaimedDeliveryAndCountsAnAttemptWhenTheSendThrows() {
    FakeBus bus = new FakeBus();
    DeliveryRepository repo = mock(DeliveryRepository.class);
    DeliveryId ok = new DeliveryId(UUID.randomUUID());
    DeliveryId boom = new DeliveryId(UUID.randomUUID());
    when(repo.claimDue(any(), any(), anyInt())).thenReturn(List.of(boom, ok));
    bus.answer =
        c -> {
          if (c instanceof SendDelivery s && s.deliveryId().equals(boom)) {
            throw new IllegalStateException("rollback");
          }
          return Result.success();
        };

    new DeliveryWorker(bus, repo, CLOCK, IDS, settings(10, 1)).runOnce();

    assertThat(bus.count(SendDelivery.class)).isEqualTo(2);
    assertThat(bus.sent)
        .filteredOn(c -> c instanceof RecordDeliveryFailure)
        .singleElement()
        .satisfies(c -> assertThat(((RecordDeliveryFailure) c).deliveryId()).isEqualTo(boom));
  }

  @Test
  void workerSurvivesAFailureToRecordTheFailure() {
    FakeBus bus = new FakeBus();
    DeliveryRepository repo = mock(DeliveryRepository.class);
    when(repo.claimDue(any(), any(), anyInt()))
        .thenReturn(List.of(new DeliveryId(UUID.randomUUID())));
    bus.answer =
        c -> {
          throw new IllegalStateException("down");
        };
    new DeliveryWorker(bus, repo, CLOCK, IDS, settings(10, 1)).runOnce();
    assertThat(bus.sent).hasSize(2);
  }

  private static UserAccountId user() {
    return new UserAccountId(UUID.randomUUID());
  }

  @Test
  void digestLoopsBatchesUntilNothingIsLeft() {
    FakeBus bus = new FakeBus();
    DigestItemRepository items = mock(DigestItemRepository.class);
    List<UserAccountId> first = List.of(user(), user());
    List<UserAccountId> second = List.of(user());
    List<UserAccountId> none = List.of();
    when(items.claimPendingRecipients(2)).thenReturn(first).thenReturn(second).thenReturn(none);

    new DigestScheduler(bus, items, IDS, settings(2, 10)).runOnce();

    assertThat(bus.count(SendDigest.class)).isEqualTo(3);
    verify(items, times(3)).claimPendingRecipients(2);
  }

  @Test
  void digestStopsAtTheMaximumNumberOfBatches() {
    FakeBus bus = new FakeBus();
    DigestItemRepository items = mock(DigestItemRepository.class);
    when(items.claimPendingRecipients(1)).thenAnswer(i -> List.of(user()));

    new DigestScheduler(bus, items, IDS, settings(1, 3)).runOnce();

    verify(items, times(3)).claimPendingRecipients(1);
    assertThat(bus.count(SendDigest.class)).isEqualTo(3);
  }

  @Test
  void digestEndsWhenOnlyFailingRecipientsAreLeft() {
    FakeBus bus = new FakeBus();
    DigestItemRepository items = mock(DigestItemRepository.class);
    when(items.claimPendingRecipients(5)).thenReturn(List.of(user()));
    bus.answer =
        c -> {
          throw new IllegalStateException("x");
        };

    new DigestScheduler(bus, items, IDS, settings(5, 50)).runOnce();

    verify(items, times(1)).claimPendingRecipients(5);
    assertThat(bus.sent).hasSize(1);
  }

  @Test
  void digestDoesNotRetryAFailedRecipientButContinuesWithOthers() {
    FakeBus bus = new FakeBus();
    DigestItemRepository items = mock(DigestItemRepository.class);
    UserAccountId bad = user();
    UserAccountId good = user();
    List<UserAccountId> both = List.of(bad, good);
    List<UserAccountId> onlyBad = List.of(bad);
    when(items.claimPendingRecipients(5)).thenReturn(both).thenReturn(onlyBad);
    bus.answer =
        c ->
            ((SendDigest) c).recipient().equals(bad)
                ? Result.failure(Error.unavailable("UP_DOWN", "x"))
                : Result.success();

    new DigestScheduler(bus, items, IDS, settings(5, 50)).runOnce();

    assertThat(bus.sent).hasSize(2);
    verify(items, times(2)).claimPendingRecipients(5);
  }
}
