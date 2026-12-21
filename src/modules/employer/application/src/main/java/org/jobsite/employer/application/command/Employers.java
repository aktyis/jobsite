package org.jobsite.employer.application.command;

import java.net.URI;
import java.util.Locale;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.ReferenceList;
import org.jobsite.employer.domain.policy.EmployerAccess;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Shared steps of the BC-05 command handlers. */
final class Employers {

  private Employers() {}

  static Result<Employer> load(EmployerRepository employers, EmployerId id) {
    return employers
        .findById(id)
        .map(Result::success)
        .orElseGet(() -> Result.failure(EmployerErrors.notFound()));
  }

  /** Loads the employer and checks that the actor is one of ITS owners (INV-12, B-1). */
  static Result<Employer> loadAsOwner(EmployerRepository employers, EmployerId id, Actor actor) {
    return load(employers, id)
        .flatMap(e -> EmployerAccess.requireOwner(e, actor).map(v -> e));
  }

  /** {@code null} allowed; otherwise an absolute http(s) URL with a host. */
  static Result<Void> checkWebsite(URI website) {
    if (website == null) {
      return Result.success();
    }
    String scheme = website.getScheme() == null ? "" : website.getScheme().toLowerCase(Locale.ROOT);
    return (scheme.equals("http") || scheme.equals("https")) && website.getHost() != null
        ? Result.success()
        : Result.failure(EmployerErrors.invalidUrl());
  }

  /** Industry and company size must exist in BC-02 (XR-47); {@code null} means not given. */
  static Result<Void> checkCodes(TaxonomyReader taxonomy, String industry, String size) {
    if (industry != null && !taxonomy.referenceValueExists(ReferenceList.INDUSTRY, industry)) {
      return Result.failure(EmployerErrors.unknownIndustry());
    }
    if (size != null && !taxonomy.referenceValueExists(ReferenceList.COMPANY_SIZE, size)) {
      return Result.failure(EmployerErrors.unknownCompanySize());
    }
    return Result.success();
  }
}
