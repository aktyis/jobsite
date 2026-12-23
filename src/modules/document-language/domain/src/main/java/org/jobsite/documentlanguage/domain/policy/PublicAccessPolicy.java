package org.jobsite.documentlanguage.domain.policy;

import org.jobsite.documentlanguage.domain.model.DocumentPurpose;

/** Which purposes may be read without a signed URL (package §7; INV-BC03-05, -10). */
public final class PublicAccessPolicy {

  private PublicAccessPolicy() {}

  public static boolean mayBePublic(DocumentPurpose purpose) {
    return purpose == DocumentPurpose.COMPANY_LOGO || purpose == DocumentPurpose.COMPANY_IMAGE;
  }
}
