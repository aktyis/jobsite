package org.jobsite.employer.api.dto;

import java.util.UUID;

/** 201 of {@code POST /employers}. */
public record RegisterEmployerResponse(UUID employerId, String status, String registrationStep) {}
