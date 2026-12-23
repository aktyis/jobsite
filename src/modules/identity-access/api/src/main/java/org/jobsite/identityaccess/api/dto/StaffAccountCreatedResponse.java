package org.jobsite.identityaccess.api.dto;

import java.util.UUID;

/** Result of {@code POST /admin/staff-accounts} (§12). */
public record StaffAccountCreatedResponse(UUID userAccountId) {}
