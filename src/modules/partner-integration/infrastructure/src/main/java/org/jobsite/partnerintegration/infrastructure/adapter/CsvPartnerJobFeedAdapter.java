package org.jobsite.partnerintegration.infrastructure.adapter;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.port.FeedSource;
import org.jobsite.partnerintegration.domain.port.FeedUnreadableException;
import org.jobsite.partnerintegration.domain.port.PartnerJobFeed;
import org.jobsite.partnerintegration.domain.port.UploadedFile;

/**
 * {@link PartnerJobFeed} for a CSV upload (RFC 4180): strict UTF-8, BOM stripped, the first record
 * is the header (partner field names), rows are numbered from 1 (Q-BC08-P12). The file is parsed
 * eagerly so every defect surfaces as one {@link FeedUnreadableException} (and never echoes a
 * value).
 */
public final class CsvPartnerJobFeedAdapter implements PartnerJobFeed {

  private static final CSVFormat FORMAT =
      CSVFormat.RFC4180.builder().setIgnoreEmptyLines(true).build();

  @Override
  public Stream<RawPartnerJob> read(FeedSource source) {
    UploadedFile file = (UploadedFile) source;
    String text = decode(file.content());
    List<RawPartnerJob> rows = new ArrayList<>();
    try (CSVParser parser = FORMAT.parse(new StringReader(text))) {
      List<String> header = null;
      int number = 0;
      for (CSVRecord record : parser) {
        if (header == null) {
          header = header(record);
          continue;
        }
        number++;
        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < header.size() && i < record.size(); i++) {
          fields.put(header.get(i), record.get(i));
        }
        rows.add(new RawPartnerJob(number, fields));
      }
      if (header == null) {
        throw new FeedUnreadableException("the file has no header row");
      }
    } catch (IOException | UncheckedIOException | IllegalStateException e) {
      throw new FeedUnreadableException("the file is not valid CSV");
    }
    return rows.stream();
  }

  private static String decode(byte[] content) {
    if (content == null || content.length == 0) {
      throw new FeedUnreadableException("the file is empty");
    }
    String text;
    try {
      text =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(content))
              .toString();
    } catch (CharacterCodingException e) {
      throw new FeedUnreadableException("the file is not UTF-8");
    }
    return text.startsWith("\uFEFF") ? text.substring(1) : text;
  }

  private static List<String> header(CSVRecord record) {
    List<String> names = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String name : record) {
      if (name == null || name.isBlank()) {
        throw new FeedUnreadableException("the header has a blank column name");
      }
      if (!seen.add(name)) {
        throw new FeedUnreadableException("the header repeats a column name");
      }
      names.add(name);
    }
    return names;
  }
}
