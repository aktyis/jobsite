package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** Startup probe: is {@code tesseract} on PATH with the given language data (Q-BC03-PL-04)? */
public final class TesseractAvailability {

  private TesseractAvailability() {}

  public static boolean available(List<String> languages) {
    try {
      Process p = new ProcessBuilder("tesseract", "--list-langs").redirectErrorStream(true).start();
      if (!p.waitFor(20, TimeUnit.SECONDS)) {
        p.destroyForcibly();
        return false;
      }
      String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      Set<String> langs =
          Arrays.stream(out.split("\\R")).map(String::trim).collect(Collectors.toSet());
      return p.exitValue() == 0 && langs.containsAll(languages);
    } catch (IOException e) {
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
