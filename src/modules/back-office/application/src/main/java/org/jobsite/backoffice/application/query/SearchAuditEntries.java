package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Audit search, newest first. */
public record SearchAuditEntries(AuditFilter filter, int page, int size, Actor actor)
    implements Query<Page<AuditEntryView>> {}
