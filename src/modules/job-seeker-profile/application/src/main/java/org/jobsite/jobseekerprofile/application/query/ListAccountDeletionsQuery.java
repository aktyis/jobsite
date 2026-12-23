package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;

/** Deletion processes for ADMIN with MFA (SAGA-AD-4). */
public record ListAccountDeletionsQuery(
    AccountDeletionState state, int page, int size, Actor requester)
    implements Query<Page<AccountDeletionAdminDto>> {}
