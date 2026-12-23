package org.jobsite.identityaccess.api.dto;

import java.util.List;

/** Body of {@code POST /admin/staff-accounts} (§12). */
public record CreateStaffAccountRequest(
    String email, String mobile, List<String> roles, String preferredLanguage) {}
