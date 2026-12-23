package org.jobsite.kernel.integration.support;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base of every Spring-based kernel integration test. All subclasses share ONE application context
 * (same configuration, so Spring's context cache reuses it), hence one relay and one inbox
 * processor on one database. Tests isolate themselves by using fresh aggregate ids.
 *
 * <p>Profiles: {@code it} (Foundations §7.2: stub security, Testcontainers) and {@code local} (§6.3
 * item 8: the inbox replay actuator endpoint is enabled in local/docker only; K-65).
 */
@SpringBootTest(
    classes = KernelTestApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.flyway.enabled=false",
      "jobsite.security.mode=stub",
      "jobsite.messaging.max-attempts=3",
      "management.endpoints.web.exposure.include=health,inbox"
    })
@ActiveProfiles({"local", "it"})
@Tag("KERNEL")
// A builder that delivered synchronously inside afterCommit would block send() on a held inbox
// lock; the timeout turns such a hang into a failure (contract: trace "Builder contract" C4).
@Timeout(value = 120, unit = TimeUnit.SECONDS)
public abstract class KernelIntegrationTest {

  /** Foundations §6.3 item 7 with max-attempts=3: attempts at t0, t0+1 s, t0+6 s. */
  protected static final int MAX_ATTEMPTS = 3;

  @Autowired protected JdbcClient jdbc;
  @Autowired protected DataSource dataSource;
  @Autowired protected CommandBus commandBus;
  @Autowired protected QueryBus queryBus;
  @Autowired protected HandlerScript script;
  @Autowired protected ContextProbe probe;

  @LocalServerPort protected int port;

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(25));
  }

  /** timestamptz column value (pgjdbc returns Timestamp or OffsetDateTime) as Instant. */
  protected static Instant toInstant(Object timestamp) {
    if (timestamp instanceof Timestamp ts) {
      return ts.toInstant();
    }
    if (timestamp instanceof OffsetDateTime odt) {
      return odt.toInstant();
    }
    throw new AssertionError("unexpected timestamptz value " + timestamp);
  }

  protected static String fresh() {
    return UUID.randomUUID().toString();
  }

  // ---------------------------------------------------------------- outbox (§6.2 item 3)

  protected List<Map<String, Object>> outbox(String schema, String aggregateId) {
    return jdbc.sql("SELECT * FROM " + schema + ".outbox WHERE aggregate_id = :a ORDER BY position")
        .param("a", aggregateId)
        .query()
        .listOfRows();
  }

  protected List<Map<String, Object>> outbox(String schema, String aggregateId, String eventType) {
    return jdbc.sql(
            "SELECT * FROM "
                + schema
                + ".outbox WHERE aggregate_id = :a AND event_type = :t ORDER BY position")
        .param("a", aggregateId)
        .param("t", eventType)
        .query()
        .listOfRows();
  }

  // ---------------------------------------------------------------- inbox (§6.3 item 1)

  protected List<Map<String, Object>> inbox(String schema, String handlerName, String aggregateId) {
    return jdbc.sql(
            "SELECT * FROM "
                + schema
                + ".inbox WHERE handler_name = :h AND aggregate_id = :a ORDER BY source_position")
        .param("h", handlerName)
        .param("a", aggregateId)
        .query()
        .listOfRows();
  }

  protected List<Map<String, Object>> inboxForAggregate(String schema, String aggregateId) {
    return jdbc.sql(
            "SELECT * FROM " + schema + ".inbox WHERE aggregate_id = :a ORDER BY source_position")
        .param("a", aggregateId)
        .query()
        .listOfRows();
  }

  /**
   * Status of the inbox row of {@code handlerName} for the event with payload step {@code step}.
   */
  protected String inboxStatusOfStep(
      String schema, String handlerName, String aggregateId, int step) {
    List<String> statuses =
        jdbc.sql(
                "SELECT status FROM "
                    + schema
                    + ".inbox WHERE handler_name = :h AND aggregate_id = :a"
                    + " AND (payload ->> 'step')::int = :s")
            .param("h", handlerName)
            .param("a", aggregateId)
            .param("s", step)
            .query(String.class)
            .list();
    return statuses.isEmpty() ? null : statuses.get(0);
  }

  protected Map<String, Object> inboxRowOfStep(
      String schema, String handlerName, String aggregateId, int step) {
    return jdbc.sql(
            "SELECT * FROM "
                + schema
                + ".inbox WHERE handler_name = :h AND aggregate_id = :a"
                + " AND (payload ->> 'step')::int = :s")
        .param("h", handlerName)
        .param("a", aggregateId)
        .param("s", step)
        .query()
        .singleRow();
  }

  // ---------------------------------------------------------------- fixture tables

  /** Steps of the committed handler invocations, in commit order. */
  protected List<Integer> handledSteps(String schema, String handlerName, String aggregateId) {
    return jdbc.sql(
            "SELECT step FROM "
                + schema
                + ".handled WHERE handler_name = :h AND aggregate_id = :a ORDER BY seq")
        .param("h", handlerName)
        .param("a", aggregateId)
        .query(Integer.class)
        .list();
  }

  protected int handledCount(String schema, String handlerName, String aggregateId) {
    return handledSteps(schema, handlerName, aggregateId).size();
  }

  protected boolean itemExists(String schema, UUID id) {
    Integer n =
        jdbc.sql("SELECT count(*) FROM " + schema + ".item WHERE id = :id")
            .param("id", id)
            .query(Integer.class)
            .single();
    return n > 0;
  }

  /** SubscriberReacted rows that {@code handlerName} wrote into its module's outbox. */
  protected List<Map<String, Object>> reactions(
      String schema, String handlerName, String aggregateId) {
    return jdbc.sql(
            "SELECT * FROM "
                + schema
                + ".outbox WHERE aggregate_id = :a AND event_type = 'SubscriberReacted'"
                + " AND payload ->> 'handlerName' = :h ORDER BY position")
        .param("a", aggregateId)
        .param("h", handlerName)
        .query()
        .listOfRows();
  }

  // ---------------------------------------------------------------- delivery blocking

  /**
   * Holds a SHARE lock on the given schemas' inbox tables on a separate connection. Inserts into
   * those inboxes (deliveries) wait until {@link HeldLock#close()}; reads are not blocked. Used to
   * observe the outbox while delivery to a subscriber cannot complete (K-50, K-53).
   */
  protected HeldLock holdInboxes(String... schemas) throws SQLException {
    Connection connection = dataSource.getConnection();
    connection.setAutoCommit(false);
    try (Statement statement = connection.createStatement()) {
      for (String schema : schemas) {
        statement.execute("LOCK TABLE " + schema + ".inbox IN SHARE MODE");
      }
    } catch (SQLException e) {
      connection.rollback();
      connection.close();
      throw e;
    }
    return new HeldLock(connection);
  }

  /** A held table lock; closing it releases the lock. */
  public static final class HeldLock implements AutoCloseable {
    private final Connection connection;

    HeldLock(Connection connection) {
      this.connection = connection;
    }

    @Override
    public void close() throws SQLException {
      try {
        connection.rollback();
      } finally {
        connection.close();
      }
    }
  }
}
