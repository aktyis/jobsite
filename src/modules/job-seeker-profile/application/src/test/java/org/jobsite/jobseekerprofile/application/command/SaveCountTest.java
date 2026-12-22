package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.junit.jupiter.api.Test;

/** T1: {@code Seekers.change} is the write path of every seeker command. */
class SaveCountTest {

  private final InMemorySeekers repository = new InMemorySeekers();
  private final Seekers seekers = new Seekers(repository);

  @Test
  void successfulChangeIsSavedOnce() {
    JobSeeker s = TestSeekers.active();
    repository.add(s);
    Result<String> r = seekers.change(s.id(), x -> Result.success("ok"));
    assertThat(r.value()).isEqualTo("ok");
    assertThat(repository.saves).isEqualTo(1);
  }

  @Test
  void failedChangeIsNotSaved() {
    JobSeeker s = TestSeekers.active();
    repository.add(s);
    Result<Void> r =
        seekers.change(s.id(), x -> Result.failure(JobSeekerProfileErrors.fieldInvalid()));
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(repository.saves).isZero();
  }

  @Test
  void unknownSeekerIsNotFound() {
    Result<Void> r = seekers.change(new JobSeekerId(UUID.randomUUID()), x -> Result.success());
    assertThat(r).isNotNull();
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.NOT_FOUND);
    Result<Boolean> c =
        seekers.changeIfChanged(new JobSeekerId(UUID.randomUUID()), x -> Result.success(true));
    assertThat(c.error().code()).isEqualTo(JobSeekerProfileErrors.NOT_FOUND);
    assertThat(repository.saves).isZero();
  }
}
