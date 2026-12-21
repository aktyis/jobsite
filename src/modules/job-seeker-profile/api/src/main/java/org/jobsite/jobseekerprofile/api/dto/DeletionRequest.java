package org.jobsite.jobseekerprofile.api.dto;

/** Body of {@code POST /job-seekers/me/deletion-request}. */
public record DeletionRequest(boolean confirmed) {}
