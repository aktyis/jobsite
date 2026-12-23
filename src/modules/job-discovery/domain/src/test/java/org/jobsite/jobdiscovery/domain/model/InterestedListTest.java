package org.jobsite.jobdiscovery.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import org.jobsite.jobdiscovery.domain.event.SavedJobAdded;
import org.junit.jupiter.api.Test;

class InterestedListTest {

  @Test
  void u01ToggleAddsAndRecordsEvent() {
    InterestedList l = InterestedList.createFor(seeker(1), T0);
    assertThat(l.toggle(job(1), T1)).isEqualTo(ToggleResult.ADDED);
    assertThat(l.contains(job(1))).isTrue();
    assertThat(l.savedJobs()).hasSize(1);
    assertThat(l.savedJobs().get(0).savedAt()).isEqualTo(T1);
    assertThat(l.pullDomainEvents()).containsExactly(new SavedJobAdded(seeker(1), job(1), T1));
  }

  @Test
  void u02ToggleRemovesWithoutEvent() {
    InterestedList l = InterestedList.createFor(seeker(1), T0);
    l.toggle(job(1), T1);
    l.pullDomainEvents();
    assertThat(l.toggle(job(1), T2)).isEqualTo(ToggleResult.REMOVED);
    assertThat(l.contains(job(1))).isFalse();
    assertThat(l.pullDomainEvents()).isEmpty();
  }

  @Test
  void u03ThreeTogglesEndSavedWithOneEntry() {
    InterestedList l = InterestedList.createFor(seeker(1), T0);
    l.toggle(job(1), T1);
    l.toggle(job(1), T1);
    l.toggle(job(1), T2);
    assertThat(l.contains(job(1))).isTrue();
    assertThat(l.savedJobs()).hasSize(1);
  }

  @Test
  void otherJobsAreNotTouched() {
    InterestedList l = InterestedList.createFor(seeker(1), T0);
    l.toggle(job(1), T1);
    l.toggle(job(2), T1);
    l.toggle(job(1), T2);
    assertThat(l.savedJobs()).extracting(SavedJob::jobPostingId).containsExactly(job(2));
    assertThat(l.jobSeekerId()).isEqualTo(seeker(1));
    assertThat(l.createdAt()).isEqualTo(T0);
    assertThat(l.version()).isZero();
  }

  @Test
  void rehydrateKeepsStateAndVersion() {
    InterestedList l =
        InterestedList.rehydrate(seeker(1), 4L, T0, java.util.List.of(new SavedJob(job(1), T1)));
    assertThat(l.version()).isEqualTo(4L);
    assertThat(l.contains(job(1))).isTrue();
    assertThat(l.pullDomainEvents()).isEmpty();
  }
}
