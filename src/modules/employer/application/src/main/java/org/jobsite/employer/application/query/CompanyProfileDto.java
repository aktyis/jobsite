package org.jobsite.employer.application.query;

import java.net.URI;
import java.util.List;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;

/** The public company page with BC-03 public URLs of logo and images (AC-18). */
public record CompanyProfileDto(EmployerPublicProfile profile, URI logoUrl, List<URI> imageUrls) {}
