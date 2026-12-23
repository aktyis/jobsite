package org.jobsite.documentlanguage.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** Why a file is stored (package §2); decides the upload policy and public readability. */
public enum DocumentPurpose implements ValueObject {
  CV,
  SUPPLEMENTARY_DOCUMENT,
  COMPANY_DOCUMENT,
  COMPANY_LOGO,
  COMPANY_IMAGE
}
