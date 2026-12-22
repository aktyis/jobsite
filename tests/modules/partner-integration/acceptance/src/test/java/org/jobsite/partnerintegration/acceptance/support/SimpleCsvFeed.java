package org.jobsite.partnerintegration.acceptance.support;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.port.FeedSource;
import org.jobsite.partnerintegration.domain.port.FeedUnreadableException;
import org.jobsite.partnerintegration.domain.port.PartnerJobFeed;
import org.jobsite.partnerintegration.domain.port.UploadedFile;

/**
 * Minimal {@link PartnerJobFeed} for level A (slice plan S5: "FakePartnerJobFeed ... test-designer
 * choice"): strict UTF-8 (one leading BOM stripped), first line = header (non-blank, unique names),
 * comma-separated values without quoting, LF or CRLF, empty lines skipped, {@code rowNumber} =
 * 1-based data-row index (Q-BC08-P12). A column missing at the end of a line is absent from the
 * row's map. Unreadable content throws {@link FeedUnreadableException}. RFC 4180 quoting is the real
 * {@code CsvPartnerJobFeedAdapter}'s job (T-BC08-I06).
 */
public final class SimpleCsvFeed implements PartnerJobFeed {

  @Override
  public Stream<RawPartnerJob> read(FeedSource source) {
    if (!(source instanceof UploadedFile file)) {
      throw new IllegalArgumentException("unsupported feed source " + source);
    }
    String text;
    try {
      text =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(file.content()))
              .toString();
    } catch (CharacterCodingException e) {
      throw new FeedUnreadableException("file is not UTF-8");
    }
    if (text.startsWith("﻿")) {
      text = text.substring(1);
    }
    List<String> lines = text.lines().filter(l -> !l.isEmpty()).toList();
    if (lines.isEmpty()) {
      throw new FeedUnreadableException("file has no header row");
    }
    String[] header = lines.get(0).split(",", -1);
    Set<String> seen = new HashSet<>();
    for (String h : header) {
      if (h.isBlank() || !seen.add(h)) {
        throw new FeedUnreadableException("blank or duplicate header name");
      }
    }
    return IntStream.range(1, lines.size())
        .mapToObj(i -> {
          String[] values = lines.get(i).split(",", -1);
          Map<String, String> fields = new LinkedHashMap<>();
          for (int c = 0; c < header.length && c < values.length; c++) {
            fields.put(header[c], values[c]);
          }
          return new RawPartnerJob(i, fields);
        });
  }
}
