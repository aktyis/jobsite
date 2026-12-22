package org.jobsite.jobposting.domain.model;

public sealed interface PostingSource permits EmployerSource, PartnerSource {
  SourceType type();
}
