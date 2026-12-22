package org.jobsite.buildingblocks.testing;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * The singleton PostgreSQL container of the integration tests (Foundations §5.9, §10.5; builder
 * contract questions.md §K P1-KRN-S8). Use
 * {@code @ImportTestcontainers(PostgresTestContainer.class)}: Spring starts the container once per
 * JVM and derives the DataSource from it ({@code @ServiceConnection}).
 */
public interface PostgresTestContainer {

  /** {@code postgres:16-alpine}, as in docker-compose (Foundations §7.1). */
  @Container @ServiceConnection PostgreSQLContainer<?> POSTGRES = new SingletonPostgres();

  /**
   * Stays up for the whole JVM: a closing Spring context (for example after a class with
   * {@code @DirtiesContext}) must not stop the database that other cached contexts still use. The
   * JVM ends with a shutdown hook that really stops it, so nothing leaks when Ryuk is disabled
   * (Ryuk stays enabled and is the second line). {@code close()} also goes through {@code stop()}
   * and is therefore a no-op too.
   */
  final class SingletonPostgres extends PostgreSQLContainer<SingletonPostgres> {
    SingletonPostgres() {
      super("postgres:16-alpine");
      Runtime.getRuntime().addShutdownHook(new Thread(this::reallyStop, "stop-postgres-test"));
    }

    private void reallyStop() {
      super.stop();
    }

    @Override
    public void stop() {
      // intentionally empty: see the class comment
    }
  }
}
