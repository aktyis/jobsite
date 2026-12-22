package org.jobsite.cvjobanalysis.infrastructure.persistence;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.port.SeekerLock;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Transaction-scoped advisory lock per seeker (Q-BC09-P10). */
public final class JdbcSeekerLock implements SeekerLock {

  private final JdbcClient jdbc;

  public JdbcSeekerLock(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void lock(JobSeekerId seeker) {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtext(:key))")
        .param("key", "cv-job-analysis:" + seeker.value())
        .query()
        .listOfRows();
  }
}
