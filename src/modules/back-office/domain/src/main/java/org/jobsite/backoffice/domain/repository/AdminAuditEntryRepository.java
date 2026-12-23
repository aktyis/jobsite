package org.jobsite.backoffice.domain.repository;

import java.util.Optional;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.PagedItems;

/** Insert-only store of audit entries. */
public interface AdminAuditEntryRepository {

  void save(AdminAuditEntry entry);

  Optional<AdminAuditEntry> findById(AdminAuditEntryId id);

  /** Inserts an OWNER_EVENT entry unless one exists for the same action, target and admin. */
  boolean insertOwnerEventIfAbsent(AdminAuditEntry entry);

  boolean existsAdminCommandEntry(AdminAction action, AuditTargetType targetType, String targetId);

  /** Newest first. */
  PagedItems<AdminAuditEntry> search(AuditFilter filter, int page, int size);
}
