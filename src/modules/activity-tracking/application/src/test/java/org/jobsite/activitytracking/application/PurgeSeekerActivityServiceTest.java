package org.jobsite.activitytracking.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.application.command.PurgeSeekerActivityService;
import org.jobsite.activitytracking.application.command.QueuedSignalPurger;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PurgeSeekerActivityServiceTest {

  @SuppressWarnings("unchecked")
  private static <T> T recording(Class<T> type, List<String> calls, int intResult) {
    return (T)
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, args) -> {
              if (method.isDefault() && !method.getName().equals("lockSeeker")) {
                return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
              }
              calls.add(method.getName());
              if (method.getReturnType() == int.class) {
                return intResult;
              }
              return method.getReturnType() == Optional.class ? Optional.empty() : null;
            });
  }

  @Test
  @DisplayName(
      "INV-BC10-03 purge: lock first, then records, the queued signals are removed, tombstone last")
  void purgeRemovesQueuedSignalsInsideTheSequence() {
    List<String> calls = new ArrayList<>();
    JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
    List<JobSeekerId> removedFor = new ArrayList<>();
    QueuedSignalPurger queued =
        s -> {
          calls.add("deleteQueuedSignals");
          removedFor.add(s);
          return 5;
        };
    var service =
        new PurgeSeekerActivityService(
            recording(ActivityRecordRepository.class, calls, 3),
            recording(SeekerConsentRepository.class, calls, 0),
            recording(PurgedSeekerRepository.class, calls, 0),
            queued);

    var result = service.purge(seeker, Instant.parse("2026-01-01T00:00:00Z"));

    assertThat(removedFor).containsExactly(seeker);
    assertThat(calls)
        .containsExactly(
            "lockSeeker",
            "deleteNonBusinessForSeeker",
            "anonymizeBusinessForSeeker",
            "deleteQueuedSignals",
            "delete",
            "upsert");
    assertThat(result.deleted()).isEqualTo(3);
    assertThat(result.anonymized()).isEqualTo(3);
  }

  @Test
  @DisplayName("noQueue purger removes nothing")
  void noQueue() {
    assertThat(
            QueuedSignalPurger.noQueue().deleteQueuedSignalsOf(new JobSeekerId(UUID.randomUUID())))
        .isZero();
  }
}
