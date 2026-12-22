package org.jobsite.activitytracking.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.application.command.RecordConsentService;
import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.activitytracking.domain.policy.ConsentPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The per-seeker advisory lock (Q-BC10-P08) is taken before the tombstone check, on the right id.
 */
class LockAndTrackTest {

  private static final JobSeekerId SEEKER = new JobSeekerId(UUID.randomUUID());
  private static final EmployerId EMPLOYER = new EmployerId(UUID.randomUUID());
  private static final JobPostingId JOB = new JobPostingId(UUID.randomUUID());
  private static final Instant T = Instant.parse("2026-01-01T00:00:00Z");

  private final List<String> calls = new ArrayList<>();

  private final PurgedSeekerRepository purged =
      new PurgedSeekerRepository() {
        @Override
        public boolean exists(JobSeekerId id) {
          calls.add("exists " + id.value());
          return false;
        }

        @Override
        public void upsert(org.jobsite.activitytracking.domain.model.PurgedSeeker seeker) {
          calls.add("upsert");
        }

        @Override
        public void lockSeeker(JobSeekerId id) {
          calls.add("lock " + id.value());
        }
      };

  private final ActivityRecordRepository records =
      new ActivityRecordRepository() {
        @Override
        public boolean append(ActivityRecord record) {
          calls.add("append");
          return true;
        }

        @Override
        public Optional<ActivityActorType> findActorTypeOfActivation(UUID id) {
          return Optional.empty();
        }

        @Override
        public int deleteNonBusinessForSeeker(JobSeekerId seeker) {
          return 0;
        }

        @Override
        public int anonymizeBusinessForSeeker(JobSeekerId seeker) {
          return 0;
        }

        @Override
        public int deleteExpiredBatch(ActivityType type, Instant cutoff, int limit) {
          return 0;
        }
      };

  private final SeekerConsentRepository consents =
      new SeekerConsentRepository() {
        @Override
        public Optional<SeekerConsent> find(JobSeekerId id) {
          return Optional.empty();
        }

        @Override
        public void save(SeekerConsent consent) {
          calls.add("save consent");
        }

        @Override
        public void delete(JobSeekerId id) {}
      };

  @SuppressWarnings("unchecked")
  private static <T> T unused(Class<T> type) {
    InvocationHandler h =
        (p, m, a) -> {
          throw new AssertionError("unexpected call " + m.getName());
        };
    return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, h);
  }

  private TrackActivityService tracker() {
    return new TrackActivityService(
        records,
        purged,
        new ConsentPolicy(consents),
        SignalWeightingPolicy.defaults(),
        Clock.fixed(T, ZoneOffset.UTC),
        UUID::randomUUID,
        unused(org.jobsite.buildingblocks.application.EventPublisher.class));
  }

  @Test
  @DisplayName("consent: lock the seeker first, then read the tombstone")
  void consentLocksFirst() {
    new RecordConsentService(consents, purged).record(SEEKER, true, T, UUID.randomUUID());

    assertThat(calls)
        .containsExactly("lock " + SEEKER.value(), "exists " + SEEKER.value(), "save consent");
  }

  @Test
  @DisplayName("track: a seeker actor is locked before the tombstone check")
  void trackLocksActor() {
    tracker().track(new SourceActivity.SeekerRegistered(SEEKER), UUID.randomUUID(), T);

    assertThat(calls)
        .containsExactly("lock " + SEEKER.value(), "exists " + SEEKER.value(), "append");
  }

  @Test
  @DisplayName("track: an employer actor with a seeker subject locks the subject")
  void trackLocksSubject() {
    tracker()
        .track(
            new SourceActivity.CandidateAddedToTalentPool(EMPLOYER, SEEKER), UUID.randomUUID(), T);

    assertThat(calls)
        .containsExactly("lock " + SEEKER.value(), "exists " + SEEKER.value(), "append");
  }

  @Test
  @DisplayName("track: an event without any seeker takes no lock")
  void trackWithoutSeekerTakesNoLock() {
    tracker().track(new SourceActivity.ShortlistGenerated(EMPLOYER, JOB), UUID.randomUUID(), T);

    assertThat(calls).containsExactly("append");
  }
}
