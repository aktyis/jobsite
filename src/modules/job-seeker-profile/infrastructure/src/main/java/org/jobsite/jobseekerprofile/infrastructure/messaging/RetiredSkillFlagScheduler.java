package org.jobsite.jobseekerprofile.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.jobseekerprofile.application.process.RetiredSkillFlagRunner;
import org.springframework.scheduling.annotation.Scheduled;

/** Works off retired-skill tasks (Q-BC04-PL-03): every minute by default. */
public class RetiredSkillFlagScheduler {

  private final RetiredSkillFlagRunner runner;

  public RetiredSkillFlagScheduler(RetiredSkillFlagRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner");
  }

  @Scheduled(
      fixedDelayString = "${jobsite.jobseeker.retired-skill-worker-interval:PT1M}",
      initialDelayString = "${jobsite.jobseeker.retired-skill-worker-interval:PT1M}")
  public void run() {
    runner.run();
  }
}
