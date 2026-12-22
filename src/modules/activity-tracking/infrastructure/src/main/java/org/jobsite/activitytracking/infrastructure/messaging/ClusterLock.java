package org.jobsite.activitytracking.infrastructure.messaging;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Cluster-wide "only one node at a time" guard: a session-level PostgreSQL advisory lock held on
 * one dedicated connection while the task runs. A node that does not get the lock skips the task.
 */
public class ClusterLock {

  private static final System.Logger LOG = System.getLogger(ClusterLock.class.getName());

  private final DataSource dataSource;
  private final String name;

  public ClusterLock(DataSource dataSource, String name) {
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    this.name = Objects.requireNonNull(name, "name");
  }

  /**
   * @return {@code true} if this node got the lock and ran the task, {@code false} if another node
   *     holds it (or the database is not reachable); the task's own exceptions propagate
   */
  public boolean runExclusive(Runnable task) {
    try (Connection connection = dataSource.getConnection()) {
      if (!tryLock(connection)) {
        return false;
      }
      try {
        task.run();
        return true;
      } finally {
        unlock(connection);
      }
    } catch (SQLException e) {
      LOG.log(System.Logger.Level.ERROR, "cluster lock " + name + " failed: " + e.getSQLState());
      return false;
    }
  }

  private boolean tryLock(Connection connection) throws SQLException {
    try (PreparedStatement st =
        connection.prepareStatement("SELECT pg_try_advisory_lock(hashtextextended(?, 0))")) {
      st.setString(1, name);
      try (ResultSet rs = st.executeQuery()) {
        return rs.next() && rs.getBoolean(1);
      }
    }
  }

  private void unlock(Connection connection) {
    try (PreparedStatement st =
        connection.prepareStatement("SELECT pg_advisory_unlock(hashtextextended(?, 0))")) {
      st.setString(1, name);
      st.execute();
    } catch (SQLException e) {
      LOG.log(System.Logger.Level.WARNING, "cluster lock " + name + " not released explicitly");
    }
  }
}
