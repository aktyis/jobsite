package org.jobsite.documentlanguage.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** How raw text was obtained from a document (package §5.3). */
public enum ExtractionMethod implements ValueObject {
  NATIVE,
  OCR
}
