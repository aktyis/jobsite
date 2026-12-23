package org.jobsite.jobposting.application.query;

import java.util.Objects;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;
import org.jobsite.jobposting.domain.port.EmployerNamePort;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;

/** What the query handlers need; the root module narrows its dependencies to this. */
public record QueryDependencies(
    JobPostingRepository postings,
    EmployerMembershipPort memberships,
    EmployerNamePort employerNames,
    TaxonomyCodeChecker taxonomy,
    JsonLdSerializer jsonLd) {

  public QueryDependencies {
    Objects.requireNonNull(postings, "postings");
    Objects.requireNonNull(memberships, "memberships");
    Objects.requireNonNull(employerNames, "employerNames");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(jsonLd, "jsonLd");
  }
}
