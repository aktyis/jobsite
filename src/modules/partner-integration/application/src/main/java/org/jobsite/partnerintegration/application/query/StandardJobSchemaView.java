package org.jobsite.partnerintegration.application.query;

import java.net.URI;
import java.util.List;

/** The standard job schema for partners (US-50 AC3, AC-BC08-04); the guide URL may be null. */
public record StandardJobSchemaView(List<StandardFieldView> fields, URI onboardingGuideUrl) {}
