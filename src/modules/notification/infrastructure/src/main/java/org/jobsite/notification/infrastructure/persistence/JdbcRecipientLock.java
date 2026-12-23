package org.jobsite.notification.infrastructure.persistence;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.port.RecipientLock;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Transaction-scoped advisory lock per recipient, namespaced {@code notification:}. */
public final class JdbcRecipientLock implements RecipientLock {

  private final JdbcClient jdbc;

  public JdbcRecipientLock(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void lock(UserAccountId recipient) {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "notification:" + recipient.value())
        .query()
        .listOfRows();
  }
}
