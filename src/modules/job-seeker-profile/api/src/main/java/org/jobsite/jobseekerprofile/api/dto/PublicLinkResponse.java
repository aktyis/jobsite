package org.jobsite.jobseekerprofile.api.dto;

import java.util.List;

/** Answer of {@code PUT /job-seekers/me/public-link}; {@code url} = {@code qrPayload}. */
public record PublicLinkResponse(
    boolean enabled, String url, String qrPayload, List<String> publicFields) {}
