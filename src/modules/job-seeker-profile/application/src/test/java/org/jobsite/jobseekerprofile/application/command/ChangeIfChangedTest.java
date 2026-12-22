package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.junit.jupiter.api.Test;

/** Code review N5: retired-skill flagging writes only when a flag changes. */
class ChangeIfChangedTest {

  private final InMemorySeekers repository = new InMemorySeekers();
  private final FlagRetiredSkillsHandler handler =
      new FlagRetiredSkillsHandler(new Seekers(repository));

  @Test
  void flagsOnceAndSkipsTheWriteWhenNothingChanges() {
    JobSeeker s = TestSeekers.active();
    TestSeekers.withLevel2Sections(s);
    repository.add(s);

    assertThat(
            handler
                .handle(new FlagRetiredSkillsCommand(s.id(), Set.of(new SkillCode("JAVA"))))
                .isSuccess())
        .isTrue();
    assertThat(s.skillEntries().get(0).retiredFlag()).isTrue();
    assertThat(repository.saves).isEqualTo(1);

    handler.handle(new FlagRetiredSkillsCommand(s.id(), Set.of(new SkillCode("JAVA"))));
    handler.handle(new FlagRetiredSkillsCommand(s.id(), Set.of(new SkillCode("COBOL"))));
    assertThat(repository.saves).isEqualTo(1);
  }

  @Test
  void unknownSeekerIsSkipped() {
    assertThat(
            handler
                .handle(
                    new FlagRetiredSkillsCommand(
                        new JobSeekerId(UUID.randomUUID()), Set.of(new SkillCode("JAVA"))))
                .isSuccess())
        .isTrue();
  }
}
