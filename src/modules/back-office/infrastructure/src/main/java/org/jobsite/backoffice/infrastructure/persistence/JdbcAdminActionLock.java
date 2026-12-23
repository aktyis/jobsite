package org.jobsite.backoffice.infrastructure.persistence;

import java.util.Objects;
import org.jobsite.backoffice.domain.port.AdminActionLock;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Transaction-scoped advisory lock for the matching policy ({@code back-office:matching-policy}):
 * serialises an admin adjust or rollback with the audit of #18 across all nodes (INV-BC14-11).
 */
public final class JdbcAdminActionLock implements AdminActionLock {

  private final JdbcClient jdbc;

  public JdbcAdminActionLock(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void lockMatchingPolicy() {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "back-office:matching-policy")
        .query()
        .listOfRows();
  }
}
