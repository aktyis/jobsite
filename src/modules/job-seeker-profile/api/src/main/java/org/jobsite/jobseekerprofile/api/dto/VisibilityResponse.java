package org.jobsite.jobseekerprofile.api.dto;

/** Answer of {@code PUT /job-seekers/me/visibility}. */
public record VisibilityResponse(String visibility, boolean publicLinkActive) {}
