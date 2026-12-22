package org.jobsite.partnerintegration.api.dto;

import java.net.URI;
import java.util.List;

/** The standard job schema and the link to the onboarding guide (null if not visible). */
public record StandardJobSchemaResponse(
    List<StandardFieldResponse> fields, URI onboardingGuideUrl) {}
