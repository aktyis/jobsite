package org.jobsite.documentlanguage.acceptance.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.ExtractionMethod;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;

/**
 * {@code StubExtractionEngine} of package §13.2, scripted per file content: native text for a text
 * PDF, OCR text for a scanned image, a failure, an exception, or empty OCR text. Unscripted content
 * yields NATIVE text = the bytes as UTF-8. Engine failures carry a test-only code, so the tests
 * prove DLS maps them to {@code DOCUMENT_LANGUAGE_EXTRACTION_FAILED}.
 */
public final class StubExtractionEngine implements TextExtractionEngine {

  public static final String FAKE_FAILURE_CODE = "TEST_OCR_ENGINE_DOWN";

  private final Map<String, Supplier<Result<ExtractedText>>> script = new ConcurrentHashMap<>();

  @Override
  public Result<ExtractedText> extract(InputStream content, String contentType) {
    byte[] bytes;
    try (content) {
      bytes = content.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    Supplier<Result<ExtractedText>> scripted = script.get(key(bytes));
    if (scripted != null) {
      return scripted.get();
    }
    return Result.success(
        new ExtractedText(new String(bytes, StandardCharsets.UTF_8), ExtractionMethod.NATIVE));
  }

  public void nativeText(byte[] content, String text) {
    script.put(
        key(content), () -> Result.success(new ExtractedText(text, ExtractionMethod.NATIVE)));
  }

  public void ocrText(byte[] content, String text) {
    script.put(key(content), () -> Result.success(new ExtractedText(text, ExtractionMethod.OCR)));
  }

  /** OCR finds no text at all (scanned page without characters). */
  public void emptyOcr(byte[] content) {
    script.put(key(content), () -> Result.success(new ExtractedText("", ExtractionMethod.OCR)));
  }

  public void fails(byte[] content) {
    script.put(
        key(content),
        () -> Result.failure(Error.unavailable(FAKE_FAILURE_CODE, "OCR engine down (test)")));
  }

  public void throwsOn(byte[] content) {
    script.put(
        key(content),
        () -> {
          throw new IllegalStateException("parser crashed (test)");
        });
  }

  private static String key(byte[] content) {
    return Base64.getEncoder().encodeToString(content);
  }
}
