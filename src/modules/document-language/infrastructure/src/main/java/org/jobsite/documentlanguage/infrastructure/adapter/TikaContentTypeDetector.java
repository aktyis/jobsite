package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.apache.tika.config.TikaConfig;
import org.apache.tika.detect.Detector;
import org.apache.tika.metadata.Metadata;
import org.jobsite.documentlanguage.domain.port.ContentTypeDetector;

/**
 * Detects the type from magic bytes with Tika (package §5.1). No file name is passed, so the
 * extension can never win (INV-BC03-01). Tika marks/resets the stream.
 */
public class TikaContentTypeDetector implements ContentTypeDetector {

  private final Detector detector = TikaConfig.getDefaultConfig().getDetector();

  @Override
  public String detect(InputStream content) {
    try {
      return detector.detect(content, new Metadata()).getBaseType().toString();
    } catch (IOException e) {
      throw new UncheckedIOException("content type detection failed", e);
    }
  }
}
