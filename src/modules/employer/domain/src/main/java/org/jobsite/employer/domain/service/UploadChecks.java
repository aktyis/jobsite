package org.jobsite.employer.domain.service;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.policy.UploadRules;
import org.jobsite.employer.domain.port.DocumentStore;

/**
 * Reads the BC-03 upload rules of a purpose; BC-03 trouble is {@code _DOCUMENT_STORE_UNAVAILABLE}.
 */
public final class UploadChecks {

  private UploadChecks() {}

  public static Result<UploadRules> rules(DocumentStore documents, CompanyFilePurpose purpose) {
    try {
      UploadRules rules = documents.uploadRules(purpose);
      return rules == null
          ? Result.failure(EmployerErrors.documentStoreUnavailable())
          : Result.success(rules);
    } catch (RuntimeException e) {
      return Result.failure(EmployerErrors.documentStoreUnavailable());
    }
  }
}
