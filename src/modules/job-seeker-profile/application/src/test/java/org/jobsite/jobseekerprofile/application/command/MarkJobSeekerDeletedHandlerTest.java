package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.application.command.TestSeekers.T0;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.junit.jupiter.api.Test;

/** Saga F-2: own #53 marks the seeker DELETED exactly once. */
class MarkJobSeekerDeletedHandlerTest {

  private final InMemorySeekers repository = new InMemorySeekers();
  private final MarkJobSeekerDeletedHandler handler =
      new MarkJobSeekerDeletedHandler(
          new Seekers(repository), Clock.fixed(T0.plusSeconds(30), ZoneOffset.UTC));

  @Test
  void deletesOnceAndRedeliveryIsANoOpWithoutAWrite() {
    JobSeeker s = TestSeekers.active();
    s.requestDeletion(true);
    repository.add(s);

    assertThat(handler.handle(new MarkJobSeekerDeletedCommand(s.id())).isSuccess()).isTrue();
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.DELETED);
    assertThat(s.deletedAt()).isEqualTo(T0.plusSeconds(30));
    assertThat(repository.saves).isEqualTo(1);

    assertThat(handler.handle(new MarkJobSeekerDeletedCommand(s.id())).isSuccess()).isTrue();
    assertThat(repository.saves).isEqualTo(1);
  }

  @Test
  void activeSeekerIsNotDeleted() {
    JobSeeker s = TestSeekers.active();
    repository.add(s);
    assertThat(handler.handle(new MarkJobSeekerDeletedCommand(s.id())).error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_TRANSITION);
    assertThat(repository.saves).isZero();
    assertThat(s.name()).isNotNull();
  }

  @Test
  void unknownSeekerIsNotFound() {
    assertThat(
            handler
                .handle(new MarkJobSeekerDeletedCommand(new JobSeekerId(UUID.randomUUID())))
                .error()
                .code())
        .isEqualTo(JobSeekerProfileErrors.NOT_FOUND);
  }
}
