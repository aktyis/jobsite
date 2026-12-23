package org.jobsite.jobseekerprofile.api.dto;

import java.util.List;

/** Body of {@code PUT /job-seekers/me/public-link}. */
public record PublicLinkRequest(boolean enabled, List<String> publicFields) {}
