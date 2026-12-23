package org.jobsite.taxonomy.domain.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/**
 * Reads an import file (BC02-Q04): UTF-8 (BOM allowed), comma separated, header row, RFC 4180
 * quoting. Limits: at most 5 MB and 10,000 data rows, else {@code TAXONOMY_CSV_TOO_LARGE};
 * undecodable or badly quoted text, or a duplicate header name, is {@code TAXONOMY_CSV_INVALID}.
 *
 * <p>Row numbers in row errors count non-blank logical records after the header (1 = first data
 * record), not physical lines: blank lines are skipped and a quoted field may span lines.
 */
public final class TaxonomyCsvParser {

  /** Maximum file size in bytes (5 MB). */
  public static final int MAX_BYTES = 5 * 1024 * 1024;

  /** Maximum number of data rows. */
  public static final int MAX_ROWS = 10_000;

  /** Reads at most {@link #MAX_BYTES} + 1 bytes, then parses. */
  public Result<CsvDocument> parse(InputStream in) {
    byte[] bytes;
    try {
      bytes = in.readNBytes(MAX_BYTES + 1);
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read the CSV upload", e);
    }
    if (bytes.length > MAX_BYTES) {
      return Result.failure(TaxonomyErrors.csvTooLarge());
    }
    String text;
    try {
      text =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(bytes))
              .toString();
    } catch (CharacterCodingException e) {
      return Result.failure(TaxonomyErrors.csvInvalid(1));
    }
    return parse(text);
  }

  /** Parses the text of a reader (no byte limit; the row limit applies). */
  public Result<CsvDocument> parse(Reader csv) {
    StringBuilder text = new StringBuilder();
    char[] buffer = new char[8192];
    try {
      int n;
      while ((n = csv.read(buffer)) >= 0) {
        text.append(buffer, 0, n);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read the CSV", e);
    }
    return parse(text.toString());
  }

  private static Result<CsvDocument> parse(String raw) {
    String text = raw.startsWith("\uFEFF") ? raw.substring(1) : raw;
    List<List<String>> lines = tokenize(text);
    if (lines == null || lines.isEmpty()) {
      return Result.failure(TaxonomyErrors.csvInvalid(1));
    }
    if (lines.size() - 1 > MAX_ROWS) {
      return Result.failure(TaxonomyErrors.csvTooLarge());
    }
    List<String> header = new ArrayList<>();
    for (String h : lines.get(0)) {
      String name = unguard(h).strip().toLowerCase(Locale.ROOT);
      if (!name.isEmpty() && header.contains(name)) {
        return Result.failure(TaxonomyErrors.csvInvalid(1));
      }
      header.add(name);
    }
    List<CsvDocument.CsvRecord> records = new ArrayList<>();
    for (int i = 1; i < lines.size(); i++) {
      List<String> fields = lines.get(i);
      Map<String, String> values = new LinkedHashMap<>();
      for (int c = 0; c < header.size(); c++) {
        values.put(header.get(c), c < fields.size() ? unguard(fields.get(c)) : "");
      }
      records.add(new CsvDocument.CsvRecord(i, values));
    }
    return Result.success(new CsvDocument(header, records));
  }

  /**
   * Strips the one leading {@code '} that {@link TaxonomyCsvWriter#neutralize} adds in front of a
   * formula-like cell (or a cell starting with {@code '}); other cells are returned unchanged.
   */
  static String unguard(String field) {
    if (field.length() > 1
        && field.charAt(0) == TaxonomyCsvWriter.FORMULA_GUARD
        && TaxonomyCsvWriter.FORMULA_TRIGGERS.indexOf(field.charAt(1)) >= 0) {
      return field.substring(1);
    }
    return field;
  }

  /** RFC 4180 records; blank lines skipped; {@code null} on an unterminated quote. */
  private static List<List<String>> tokenize(String text) {
    List<List<String>> lines = new ArrayList<>();
    List<String> fields = new ArrayList<>();
    StringBuilder field = new StringBuilder();
    boolean quoted = false;
    boolean anyContent = false;
    int i = 0;
    while (i < text.length()) {
      char ch = text.charAt(i);
      if (quoted) {
        if (ch == '"') {
          if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
            field.append('"');
            i += 2;
            continue;
          }
          quoted = false;
        } else {
          field.append(ch);
        }
        i++;
        continue;
      }
      switch (ch) {
        case '"' -> {
          quoted = true;
          anyContent = true;
        }
        case ',' -> {
          fields.add(field.toString());
          field.setLength(0);
          anyContent = true;
        }
        case '\r', '\n' -> {
          if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
            i++;
          }
          endLine(lines, fields, field, anyContent);
          fields = new ArrayList<>();
          field.setLength(0);
          anyContent = false;
        }
        default -> {
          field.append(ch);
          anyContent = true;
        }
      }
      i++;
    }
    if (quoted) {
      return null;
    }
    endLine(lines, fields, field, anyContent);
    return lines;
  }

  private static void endLine(
      List<List<String>> lines, List<String> fields, StringBuilder field, boolean anyContent) {
    fields.add(field.toString());
    boolean blank = !anyContent || fields.stream().allMatch(String::isBlank);
    if (!blank) {
      lines.add(List.copyOf(fields));
    }
  }
}
