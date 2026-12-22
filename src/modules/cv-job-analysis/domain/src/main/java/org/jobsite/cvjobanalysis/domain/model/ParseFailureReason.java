package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: ParseFailureReason. */
public enum ParseFailureReason implements ValueObject {
  UNSUPPORTED_FILE,
  NO_TEXT,
  LANGUAGE_UNSUPPORTED,
  NO_FIELDS_EXTRACTED,
  PARSER_ERROR
}
