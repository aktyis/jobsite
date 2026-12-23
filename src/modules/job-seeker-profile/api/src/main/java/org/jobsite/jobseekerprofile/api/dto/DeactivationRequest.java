package org.jobsite.jobseekerprofile.api.dto;

/** Body of {@code POST /job-seekers/me/deactivation}. */
public record DeactivationRequest(boolean confirmed, String reason) {}
