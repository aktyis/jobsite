package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * T-BC11-I17 (SHOULD, reported, not gating): {@code matchPercentages} for 200 jobs on 10 000 match
 * rows, p95 over 50 runs. The test asserts correctness and logs the p95; it asserts no time bound.
 */
class PerformanceIT extends MatchingIntegrationTest {

  private static final Logger LOG = LoggerFactory.getLogger(PerformanceIT.class);

  @Autowired RankedResultsReader reader;

  @Test
  @DisplayName(
      "T-BC11-I17 matchPercentages with 200 ids on 10 000 match rows answers 200 percentages in each of 50 runs; the p95 is reported in the log (no time bound)")
  void matchPercentagesOnTenThousandRows() {
    EmployerId employer = newEmployer();
    List<JobPostingId> jobs = new ArrayList<>();
    for (int i = 0; i < 200; i++) {
      JobPostingId j = newJob();
      jobs.add(j);
      seedJobNoWait(j, employer, 1);
    }
    awaitJobViews(200, Duration.ofSeconds(120));
    settle();
    List<JobSeekerId> seekers = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      JobSeekerId s = newSeeker();
      seekers.add(s);
      seedSeekerNoWait(seekerView(s, 1, 100));
    }
    awaitSeekerViews(50, Duration.ofSeconds(60));
    settle();
    assertThat(count("SELECT count(*) FROM matching.match")).isEqualTo(10_000);

    List<Long> millis = new ArrayList<>();
    for (int run = 0; run < 50; run++) {
      long start = System.nanoTime();
      var percentages = reader.matchPercentages(seekers.get(run), jobs);
      millis.add((System.nanoTime() - start) / 1_000_000);
      assertThat(percentages).hasSize(200);
      assertThat(percentages.values()).containsOnly(100);
    }

    Collections.sort(millis);
    LOG.info(
        "T-BC11-I17 matchPercentages(200 ids) p95 = {} ms over 50 runs (SHOULD <= 300)",
        millis.get(47));
  }
}
