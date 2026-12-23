package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** The upload policy of one purpose (package §10; G-XQ-21). */
public record GetUploadPolicy(DocumentPurpose purpose) implements Query<UploadPolicyView> {

  public GetUploadPolicy {
    Objects.requireNonNull(purpose, "purpose");
  }
}
