package org.jobsite.documentlanguage.integration.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Whether the {@code tesseract} binary with the given language data is on PATH (host Dockerfile,
 * Q-BC03-PL-04). Only the OCR case of T-BC03-I06 may skip on it; a skip is reported as a gap in
 * {@code build/trace/BC-03.md}, never as a pass. In CI ({@link #required()}) there is no skip.
 */
public final class TesseractProbe {

  private TesseractProbe() {}

  /**
   * Whether OCR must run: environment {@code CI=true}, environment {@code JOBSITE_REQUIRE_OCR=true}
   * or system property {@code jobsite.requireOcr=true}. Then a missing Tesseract fails the test
   * instead of skipping it (P3-ENV-01).
   */
  public static boolean required() {
    return "true".equalsIgnoreCase(System.getenv("CI"))
        || "true".equalsIgnoreCase(System.getenv("JOBSITE_REQUIRE_OCR"))
        || Boolean.getBoolean("jobsite.requireOcr");
  }

  public static boolean available(String... languages) {
    try {
      Process p = new ProcessBuilder("tesseract", "--list-langs").redirectErrorStream(true).start();
      if (!p.waitFor(20, TimeUnit.SECONDS)) {
        p.destroyForcibly();
        return false;
      }
      String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      Set<String> langs =
          Arrays.stream(out.split("\\R")).map(String::trim).collect(Collectors.toSet());
      return p.exitValue() == 0 && langs.containsAll(Arrays.asList(languages));
    } catch (IOException e) {
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
