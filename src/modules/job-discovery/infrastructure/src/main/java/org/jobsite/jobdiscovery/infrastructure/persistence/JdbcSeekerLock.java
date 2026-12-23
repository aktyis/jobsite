package org.jobsite.jobdiscovery.infrastructure.persistence;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.port.SeekerLock;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Transaction-scoped advisory lock per seeker, namespaced {@code job-discovery:} so it never blocks
 * the other modules' locks of the same seeker. Taken before the tombstone check.
 */
public final class JdbcSeekerLock implements SeekerLock {

  private final JdbcClient jdbc;

  public JdbcSeekerLock(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void lock(JobSeekerId seeker) {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "job-discovery:" + seeker.value())
        .query()
        .listOfRows();
  }
}
