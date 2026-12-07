package org.jobsite.documentlanguage.domain.port;

import java.io.InputStream;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.ExtractedText;

/** Outbound ACL to text extraction / OCR (package §5.1). */
public interface TextExtractionEngine {

  Result<ExtractedText> extract(InputStream content, String contentType);
}
