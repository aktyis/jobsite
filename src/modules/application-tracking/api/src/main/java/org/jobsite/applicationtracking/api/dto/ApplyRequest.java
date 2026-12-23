package org.jobsite.applicationtracking.api.dto;

import java.util.UUID;

/** Body of the apply call. */
public record ApplyRequest(UUID jobPostingId) {}
