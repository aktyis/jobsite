package org.jobsite.documentlanguage.domain.port;

import java.io.InputStream;

/**
 * Detects the MIME type from the leading bytes, never from the file name (package §5.1). The stream
 * must support mark/reset and is left at its start.
 */
public interface ContentTypeDetector {

  String detect(InputStream content);
}
