package org.jobsite.jobseekerprofile.api.dto;

import java.util.UUID;

/** Answer of {@code POST /job-seekers}. */
public record RegisteredJobSeekerResponse(UUID jobSeekerId, String accountStatus) {}
