package org.jobsite.identityaccess.infrastructure.persistence;

import java.net.InetAddress;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccessLogEntryId;
import org.jobsite.identityaccess.domain.model.AccessLogFilter;
import org.jobsite.identityaccess.domain.model.AccessLogPage;
import org.jobsite.identityaccess.domain.model.AccessOutcome;
import org.jobsite.identityaccess.domain.model.IpAddresses;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * JDBC implementation of {@link AccessLogRepository} over the partitioned, append-only {@code
 * access_log_entry} (no JPA entity: rows are never updated, INV-BC01-13).
 */
public class JdbcAccessLogRepository implements AccessLogRepository {

  private static final String COLUMNS =
      "entry_id, occurred_at, event_type, user_account_id, actor_id, host(source_ip) AS ip,"
          + " user_agent, outcome, detail_code";

  private final JdbcClient jdbc;

  public JdbcAccessLogRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void append(AccessLogEntry e) {
    jdbc.sql(
            "INSERT INTO identity_access.access_log_entry (entry_id, occurred_at, event_type,"
                + " user_account_id, actor_id, source_ip, user_agent, outcome, detail_code)"
                + " VALUES (:id, :at, :type, :user, :actor, CAST(:ip AS inet), :ua, :outcome,"
                + " :detail)")
        .param("id", e.id().value())
        .param("at", Timestamp.from(e.occurredAt()))
        .param("type", e.eventType().name())
        .param("user", e.userAccountId() == null ? null : e.userAccountId().value(), Types.OTHER)
        .param("actor", e.actorId() == null ? null : e.actorId().value(), Types.OTHER)
        .param("ip", e.sourceIp() == null ? null : e.sourceIp().getHostAddress(), Types.VARCHAR)
        .param("ua", e.userAgent(), Types.VARCHAR)
        .param("outcome", e.outcome().name())
        .param("detail", e.detailCode(), Types.VARCHAR)
        .update();
  }

  @Override
  public AccessLogPage search(AccessLogFilter filter, int page, int size) {
    List<String> where = new ArrayList<>();
    Map<String, Object> params = new LinkedHashMap<>();
    if (filter.userAccountId() != null) {
      where.add("user_account_id = :user");
      params.put("user", filter.userAccountId().value());
    }
    if (!filter.eventTypes().isEmpty()) {
      where.add("event_type IN (:types)");
      params.put("types", filter.eventTypes().stream().map(Enum::name).sorted().toList());
    }
    if (filter.from() != null) {
      where.add("occurred_at >= :from");
      params.put("from", Timestamp.from(filter.from()));
    }
    if (filter.to() != null) {
      where.add("occurred_at < :to");
      params.put("to", Timestamp.from(filter.to()));
    }
    if (filter.sourceIp() != null && !filter.sourceIp().isBlank()) {
      InetAddress ip = IpAddresses.parse(filter.sourceIp());
      if (ip == null) {
        return new AccessLogPage(List.of(), page, size, 0);
      }
      where.add("source_ip = CAST(:ip AS inet)");
      params.put("ip", ip.getHostAddress());
    }
    String clause = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
    long total =
        jdbc.sql("SELECT count(*) FROM identity_access.access_log_entry" + clause)
            .params(params)
            .query(Long.class)
            .single();
    List<AccessLogEntry> items =
        jdbc.sql(
                "SELECT "
                    + COLUMNS
                    + " FROM identity_access.access_log_entry"
                    + clause
                    + " ORDER BY occurred_at DESC, entry_id LIMIT :limit OFFSET :offset")
            .params(params)
            .param("limit", size)
            .param("offset", (long) page * size)
            .query((rs, n) -> map(rs))
            .list();
    return new AccessLogPage(items, page, size, total);
  }

  private static AccessLogEntry map(ResultSet rs) throws SQLException {
    UUID user = rs.getObject("user_account_id", UUID.class);
    UUID actor = rs.getObject("actor_id", UUID.class);
    String detail = rs.getString("detail_code");
    return new AccessLogEntry(
        new AccessLogEntryId(rs.getObject("entry_id", UUID.class)),
        rs.getTimestamp("occurred_at").toInstant(),
        AccessEventType.valueOf(rs.getString("event_type")),
        user == null ? null : new UserAccountId(user),
        actor == null ? null : new UserAccountId(actor),
        IpAddresses.parse(rs.getString("ip")),
        rs.getString("user_agent"),
        AccessOutcome.valueOf(rs.getString("outcome")),
        detail);
  }
}
