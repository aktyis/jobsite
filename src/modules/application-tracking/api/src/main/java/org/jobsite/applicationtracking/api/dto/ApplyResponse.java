package org.jobsite.applicationtracking.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

/** {@code SUBMITTED} with the application id, or {@code REDIRECT_TO_PARTNER} with the backlink. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplyResponse(String outcome, UUID applicationId, String redirectUrl) {}
