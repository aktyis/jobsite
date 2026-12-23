package org.jobsite.backoffice.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;

/**
 * In-memory {@code admin_audit_entry}: insert-only (there is no update or delete method in the
 * interface), insertion ordered. {@link #failOnSave} makes every {@code save} throw (T-BC14-A46).
 * The real filter semantics (inclusive bounds) are proven on SQL in the integration tests; the
 * acceptance tests use instants away from the bounds.
 */
public final class InMemoryAdminAuditEntryRepository extends MapStore<UUID, AdminAuditEntry>
    implements AdminAuditEntryRepository {

  private RuntimeException failure;

  public void failOnSave(RuntimeException failure) {
    this.failure = failure;
  }

  public void heal() {
    this.failure = null;
  }

  @Override
  public void save(AdminAuditEntry entry) {
    if (failure != null) {
      throw failure;
    }
    rows.put(entry.id().value(), entry);
    countSave();
  }

  @Override
  public Optional<AdminAuditEntry> findById(AdminAuditEntryId id) {
    return Optional.ofNullable(rows.get(id.value()));
  }

  @Override
  public boolean insertOwnerEventIfAbsent(AdminAuditEntry entry) {
    if (failure != null) {
      throw failure;
    }
    boolean exists =
        rows.values().stream()
            .anyMatch(e ->
                e.source() == AuditSource.OWNER_EVENT
                    && e.action() == entry.action()
                    && e.targetType() == entry.targetType()
                    && e.targetId().equals(entry.targetId()));
    if (exists) {
      return false;
    }
    rows.put(entry.id().value(), entry);
    countSave();
    return true;
  }

  @Override
  public boolean existsAdminCommandEntry(
      AdminAction action, AuditTargetType targetType, String targetId) {
    return rows.values().stream()
        .anyMatch(e ->
            e.source() == AuditSource.ADMIN_COMMAND
                && e.action() == action
                && e.targetType() == targetType
                && e.targetId().equals(targetId));
  }

  @Override
  public PagedItems<AdminAuditEntry> search(AuditFilter f, int page, int size) {
    List<AdminAuditEntry> hits = new ArrayList<>();
    for (AdminAuditEntry e : rows.values()) {
      boolean match =
          (f.adminId() == null || f.adminId().equals(e.adminId()))
              && (f.action() == null || f.action() == e.action())
              && (f.targetType() == null || f.targetType() == e.targetType())
              && (f.targetId() == null || f.targetId().equals(e.targetId()))
              && (f.from() == null || !e.at().isBefore(f.from()))
              && (f.to() == null || !e.at().isAfter(f.to()));
      if (match) {
        hits.add(e);
      }
    }
    // newest first; the insertion order breaks ties, latest insert first
    List<AdminAuditEntry> ordered = new ArrayList<>(hits);
    java.util.Collections.reverse(ordered);
    ordered.sort(Comparator.comparing(AdminAuditEntry::at).reversed());
    return Slices.page(ordered, page, size);
  }

  // ------------------------------------------------------------------ test helpers

  /** Every entry, in insertion order. */
  public List<AdminAuditEntry> all() {
    return List.copyOf(rows.values());
  }

  public List<AdminAuditEntry> byAction(AdminAction action) {
    return rows.values().stream().filter(e -> e.action() == action).toList();
  }

  public List<AdminAuditEntry> byTarget(String targetId) {
    return rows.values().stream().filter(e -> e.targetId().equals(targetId)).toList();
  }

  public List<AdminAuditEntry> byOutcome(ActionOutcome outcome) {
    return rows.values().stream().filter(e -> e.outcome() == outcome).toList();
  }

  /** The only entry; fails the test when there are none or several. */
  public AdminAuditEntry only() {
    if (rows.size() != 1) {
      throw new AssertionError(
          "expected exactly one audit entry but found "
              + rows.size()
              + ": "
              + all().stream().map(e -> e.action() + "/" + e.outcome()).toList());
    }
    return rows.values().iterator().next();
  }
}
