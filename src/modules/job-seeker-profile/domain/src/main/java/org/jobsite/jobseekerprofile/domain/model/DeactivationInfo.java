package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;

/** Why and by whom the account was deactivated. */
public record DeactivationInfo(String reason, boolean byAdmin, Instant at) {}
