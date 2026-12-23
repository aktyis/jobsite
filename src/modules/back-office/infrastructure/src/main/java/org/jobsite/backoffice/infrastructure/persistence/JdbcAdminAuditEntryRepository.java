package org.jobsite.backoffice.infrastructure.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Insert-only audit store. The table rejects UPDATE and DELETE (trigger); before and after are
 * stored as JSON strings and read back as text.
 */
public final class JdbcAdminAuditEntryRepository implements AdminAuditEntryRepository {

  private static final String COLUMNS =
      "id, admin_id, action, target_type, target_id, reason, before_value #>> '{}' AS before_text,"
          + " after_value #>> '{}' AS after_text, outcome, owner_error_code, source,"
          + " correlation_id, at, version";

  private static final String INSERT =
      "INSERT INTO "
          + Sql.T
          + "admin_audit_entry (id, admin_id, action, target_type, target_id, reason,"
          + " before_value, after_value, outcome, owner_error_code, source, correlation_id, at,"
          + " version) VALUES (:id, :admin, :action, :type, :target, :reason,"
          + " to_jsonb(:before::text), to_jsonb(:after::text), :outcome, :code, :source,"
          + " :correlation, :at, 0)";

  private static final RowMapper<AdminAuditEntry> MAPPER =
      (rs, n) ->
          AdminAuditEntry.rehydrate(
              new AdminAuditEntryId(Sql.uuid(rs, "id")),
              new AdminId(Sql.uuid(rs, "admin_id")),
              AdminAction.valueOf(rs.getString("action")),
              AuditTargetType.valueOf(rs.getString("target_type")),
              rs.getString("target_id"),
              rs.getString("reason"),
              rs.getString("before_text"),
              rs.getString("after_text"),
              ActionOutcome.valueOf(rs.getString("outcome")),
              rs.getString("owner_error_code"),
              AuditSource.valueOf(rs.getString("source")),
              Sql.uuid(rs, "correlation_id"),
              Sql.instant(rs, "at"),
              rs.getLong("version"));

  private final JdbcClient jdbc;

  public JdbcAdminAuditEntryRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void save(AdminAuditEntry entry) {
    insert(entry, INSERT);
  }

  @Override
  public Optional<AdminAuditEntry> findById(AdminAuditEntryId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + Sql.T + "admin_audit_entry WHERE id = :id")
        .param("id", id.value())
        .query(MAPPER)
        .optional();
  }

  /** {@code ON CONFLICT DO NOTHING}: a caught unique violation would abort the transaction. */
  @Override
  public boolean insertOwnerEventIfAbsent(AdminAuditEntry entry) {
    return insert(entry, INSERT + " ON CONFLICT DO NOTHING") == 1;
  }

  private int insert(AdminAuditEntry e, String sql) {
    return jdbc.sql(sql)
        .param("id", e.id().value())
        .param("admin", e.adminId().value())
        .param("action", e.action().name())
        .param("type", e.targetType().name())
        .param("target", e.targetId())
        .param("reason", e.reason())
        .param("before", e.before())
        .param("after", e.after())
        .param("outcome", e.outcome().name())
        .param("code", e.ownerErrorCode())
        .param("source", e.source().name())
        .param("correlation", e.correlationId())
        .param("at", Sql.ts(e.at()))
        .update();
  }

  @Override
  public boolean existsAdminCommandEntry(
      AdminAction action, AuditTargetType targetType, String targetId) {
    return jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM "
                + Sql.T
                + "admin_audit_entry WHERE source = 'ADMIN_COMMAND' AND action = :action AND"
                + " target_type = :type AND target_id = :target)")
        .param("action", action.name())
        .param("type", targetType.name())
        .param("target", targetId)
        .query(Boolean.class)
        .single();
  }

  @Override
  public PagedItems<AdminAuditEntry> search(AuditFilter f, int page, int size) {
    StringBuilder where = new StringBuilder(" WHERE true");
    List<Object[]> params = new ArrayList<>();
    if (f.adminId() != null) {
      where.append(" AND admin_id = :admin");
      params.add(new Object[] {"admin", f.adminId().value()});
    }
    if (f.action() != null) {
      where.append(" AND action = :action");
      params.add(new Object[] {"action", f.action().name()});
    }
    if (f.targetType() != null) {
      where.append(" AND target_type = :type");
      params.add(new Object[] {"type", f.targetType().name()});
    }
    if (f.targetId() != null) {
      where.append(" AND target_id = :target");
      params.add(new Object[] {"target", f.targetId()});
    }
    if (f.from() != null) {
      where.append(" AND at >= :from");
      params.add(new Object[] {"from", Sql.ts(f.from())});
    }
    if (f.to() != null) {
      where.append(" AND at <= :to");
      params.add(new Object[] {"to", Sql.ts(f.to())});
    }
    var count = jdbc.sql("SELECT count(*) FROM " + Sql.T + "admin_audit_entry" + where);
    var select =
        jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "admin_audit_entry"
                + where
                + " ORDER BY at DESC, ctid DESC LIMIT :limit OFFSET :offset");
    for (Object[] p : params) {
      count = count.param((String) p[0], p[1]);
      select = select.param((String) p[0], p[1]);
    }
    long total = count.query(Long.class).single();
    List<AdminAuditEntry> items =
        select.param("limit", size).param("offset", (long) page * size).query(MAPPER).list();
    return new PagedItems<>(items, total);
  }
}
