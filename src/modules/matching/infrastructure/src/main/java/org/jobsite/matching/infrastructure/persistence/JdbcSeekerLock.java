package org.jobsite.matching.infrastructure.persistence;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.port.SeekerLock;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Transaction-scoped advisory lock per seeker, namespaced {@code matching:}. */
public final class JdbcSeekerLock implements SeekerLock {

  private final JdbcClient jdbc;

  public JdbcSeekerLock(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void lock(JobSeekerId seeker) {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "matching:" + seeker.value())
        .query()
        .listOfRows();
  }
}
