package org.jobsite.jobposting.api.dto;

import java.util.UUID;

/** Body of the 201 of POST {@code /api/v1/job-postings}. */
public record JobPostingCreatedResponse(UUID id, String status, long version, String sourceType) {}
