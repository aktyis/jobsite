package org.jobsite.documentlanguage.acceptance.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.jobsite.documentlanguage.domain.port.ContentTypeDetector;

/**
 * {@code StubContentTypeDetector} of package §13.2: detects the type from the leading magic bytes
 * only (never from the file name), like {@code TikaContentTypeDetector}. Like Tika it needs a
 * stream that supports mark/reset and leaves it at the start.
 */
public final class MagicBytesContentTypeDetector implements ContentTypeDetector {

  @Override
  public String detect(InputStream content) {
    if (!content.markSupported()) {
      throw new IllegalArgumentException(
          "ContentTypeDetector needs a mark/reset stream (as Tika does)");
    }
    byte[] head = new byte[8];
    int n;
    try {
      content.mark(head.length);
      n = content.readNBytes(head, 0, head.length);
      content.reset();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    if (n >= 4 && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F') {
      return Codes.PDF;
    }
    if (n >= 4 && head[0] == 0x50 && head[1] == 0x4B && head[2] == 0x03 && head[3] == 0x04) {
      return Codes.DOCX;
    }
    if (n >= 8 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
      return Codes.PNG;
    }
    if (n >= 3
        && (head[0] & 0xFF) == 0xFF
        && (head[1] & 0xFF) == 0xD8
        && (head[2] & 0xFF) == 0xFF) {
      return Codes.JPEG;
    }
    return n == 0 ? "application/octet-stream" : Codes.TXT;
  }
}
