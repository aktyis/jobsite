package org.jobsite.jobdiscovery.domain.service;

import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SeoData;

/** SEO data of a job detail page (package 7, US-01 AC5). */
public final class SeoDataFactory {

  /** Length of the description. */
  public static final int DESCRIPTION_LENGTH = 160;

  private static final String SEPARATOR = " \u2013 ";

  /** Title {@code "<title> - <company>"}, first 160 characters of the summary, path /jobs/{id}. */
  public SeoData of(JobListingDocument d) {
    String company = d.companyName();
    String title = company.isBlank() ? d.title() : d.title() + SEPARATOR + company;
    String summary = d.summary() == null ? "" : d.summary();
    String description =
        summary.length() <= DESCRIPTION_LENGTH ? summary : summary.substring(0, DESCRIPTION_LENGTH);
    return new SeoData(title, description, "/jobs/" + d.jobPostingId().value());
  }
}
