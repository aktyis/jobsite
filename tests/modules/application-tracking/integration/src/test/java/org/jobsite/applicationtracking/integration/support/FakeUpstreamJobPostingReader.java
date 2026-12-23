package org.jobsite.applicationtracking.integration.support;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;

/**
 * Fake of the BC-07 {@link JobPostingReader} contract. The state is static (thread-safe) because
 * the Spring context is cached across test classes; {@link #reset()} runs before every test.
 */
public final class FakeUpstreamJobPostingReader implements JobPostingReader {

  private static final Map<JobPostingId, JobPostingView> JOBS = new ConcurrentHashMap<>();
  private static final AtomicBoolean DOWN = new AtomicBoolean();

  public static void reset() {
    JOBS.clear();
    DOWN.set(false);
  }

  public void put(JobPostingView view) {
    JOBS.put(view.jobPostingId(), view);
  }

  /** While true the reader throws, as the BC-07 facade does when its query fails (plan G1). */
  public void outage(boolean value) {
    DOWN.set(value);
  }

  /** An ACTIVE employer-sourced job with the given title (language {@code EN}). */
  public static JobPostingView employerJob(JobPostingId id, EmployerId employer, String title) {
    return view(id, "ACTIVE", "EMPLOYER", employer, null, title, "EN");
  }

  public static JobPostingView view(
      JobPostingId id,
      String status,
      String sourceType,
      EmployerId employer,
      URI backlink,
      String title,
      String titleLanguage) {
    return new JobPostingView(
        id,
        status,
        sourceType,
        employer,
        null,
        null,
        null,
        backlink,
        title,
        titleLanguage,
        null,
        null,
        null,
        List.of(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        1,
        List.of(),
        (BigDecimal) null,
        null,
        null,
        null,
        false,
        null,
        null,
        null,
        (Instant) null,
        false);
  }

  @Override
  public Optional<JobPostingView> findById(JobPostingId id) {
    if (DOWN.get()) {
      throw new IllegalStateException("BC-07 is down (test)");
    }
    return Optional.ofNullable(JOBS.get(id));
  }

  @Override
  public Optional<String> findSchemaOrgJsonLd(JobPostingId id) {
    return Optional.empty();
  }
}
