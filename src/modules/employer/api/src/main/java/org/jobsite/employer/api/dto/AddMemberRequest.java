package org.jobsite.employer.api.dto;

import java.util.UUID;

/** {@code POST /employers/{id}/members}. */
public record AddMemberRequest(UUID userAccountId, String role) {}
