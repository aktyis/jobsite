package org.jobsite.documentlanguage.contracts.api;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** Raw text extraction (native or OCR) of a stored document (BC-03 §9.3). */
public interface TextExtractor {

  /** Extracts the raw text of a stored document. */
  Result<ExtractedTextView> extract(DocumentId id);
}
