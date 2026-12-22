package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.jobsite.matching.integration.support.MatchingTestApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

/**
 * T-BC11-I09 NFR-03 (FND-Q11): with the background worker ENABLED, a #12 for one seeker against 1
 * 000 recommendable jobs is reflected in the match rows and in the recommendations within 5 s of
 * the inbox receipt. This class has its own Spring context (the worker is scheduled here and only
 * here) which is closed afterwards; the upstream fakes keep static state so that the first, cached
 * context, which keeps polling the same inbox, answers the same way.
 */
@SpringBootTest(
    classes = MatchingTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.matching.worker.enabled=true",
      "jobsite.matching.worker.poll-interval=100ms",
      "jobsite.matching.weekly-cron=-",
      "jobsite.matching.default-visibility=PUBLIC",
      "jobsite.matching.recalculation-chunk-size=200"
    })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class LatencyIT extends MatchingIntegrationTest {

  @Autowired RankedResultsReader reader;

  @Test
  @DisplayName(
      "T-BC11-I09 NFR-03 1 000 recommendable jobs, a #12 for one seeker: within 5 s of the inbox receipt all 1 000 match rows are committed and the recommendations show the best 50")
  void profileUpdateIsReflectedWithinFiveSeconds() {
    EmployerId employer = newEmployer();
    for (int i = 0; i < 1000; i++) {
      seedJobNoWait(newJob(), employer, 1);
    }
    awaitJobViews(1000, Duration.ofSeconds(180));
    await(Duration.ofSeconds(120))
        .until(() ->
            count(
                    "SELECT count(*) FROM matching.recalculation_task WHERE status IN ('PENDING', 'RUNNING')")
                == 0);
    JobSeekerId seeker = newSeeker();

    long start = System.nanoTime();
    seedSeekerNoWait(seekerView(seeker, 1, 100));
    await(Duration.ofSeconds(5))
        .until(() ->
            count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value())
                == 1000);
    long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

    assertThat(reader.recommendedJobs(seeker, 50)).hasSize(50);
    assertThat(elapsedMillis)
        .as("milliseconds from inbox receipt to 1 000 committed matches")
        .isLessThanOrEqualTo(5000);
  }
}
