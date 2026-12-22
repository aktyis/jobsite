package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.port.FeedUnreadableException;
import org.jobsite.partnerintegration.domain.port.UploadedFile;
import org.jobsite.partnerintegration.infrastructure.adapter.CsvPartnerJobFeedAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * T-BC08-I06 — {@code CsvPartnerJobFeedAdapter} (package §7 {@code PartnerJobFeed}, slice plan S5:
 * commons-csv, RFC 4180, header = partner field names, CRLF/LF, quoted commas and line breaks,
 * UTF-8 BOM stripped, strict UTF-8; Q-BC08-P12 row numbers = 1-based data-row index). Plain adapter
 * test, no database; fixture under {@code src/test/resources/csv/}.
 */
@Tag("BC-08")
class CsvPartnerJobFeedAdapterTest {

  private final CsvPartnerJobFeedAdapter adapter = new CsvPartnerJobFeedAdapter();

  private static byte[] fixture(String name) throws Exception {
    try (InputStream in = CsvPartnerJobFeedAdapterTest.class.getResourceAsStream("/csv/" + name)) {
      assertThat(in).as("fixture %s", name).isNotNull();
      return in.readAllBytes();
    }
  }

  private List<RawPartnerJob> read(byte[] content) {
    try (Stream<RawPartnerJob> rows =
        adapter.read(new UploadedFile("feed.csv", "text/csv", content))) {
      return rows.toList();
    }
  }

  private static byte[] utf8(String s) {
    return s.getBytes(StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName(
      "T-BC08-I06 UTF-8 Arabic content with a BOM, quoted commas, a quoted line break, an escaped quote, CRLF: rows parsed exactly, header names as keys (BOM stripped), row numbers 1..4")
  void parsesFixture() throws Exception {
    List<RawPartnerJob> rows = read(fixture("arabic-quoted-crlf.csv"));

    assertThat(rows).extracting(RawPartnerJob::rowNumber).containsExactly(1, 2, 3, 4);
    assertThat(rows.get(0).fields().keySet())
        .containsExactlyInAnyOrder("job_id", "title", "details", "deadline");
    assertThat(rows.get(0).fields())
        .containsEntry("job_id", "R-1")
        .containsEntry("title", "محاسب")
        .containsEntry("details", "تفاصيل، مع فاصلة, and a comma")
        .containsEntry("deadline", "31/12/2026");
    assertThat(rows.get(1).fields())
        .containsEntry("title", "Driver, heavy")
        .containsEntry("details", "Line one\nLine two")
        .containsEntry("deadline", "01/01/2027");
    assertThat(rows.get(2).fields().get("title")).isEqualTo("سائق");
    assertThat(rows.get(2).fields().get("details")).isNullOrEmpty();
    assertThat(rows.get(3).fields().get("title")).isEqualTo("He said \"hello\"");
  }

  @Test
  @DisplayName("T-BC08-I06 LF line ends work as well; a header-only file has no rows")
  void lfAndHeaderOnly() {
    List<RawPartnerJob> rows = read(utf8("job_id,title\nR-1,Nurse\nR-2,Cook\n"));

    assertThat(rows).extracting(RawPartnerJob::rowNumber).containsExactly(1, 2);
    assertThat(rows.get(1).fields()).containsEntry("job_id", "R-2").containsEntry("title", "Cook");
    assertThat(read(utf8("job_id,title\r\n"))).isEmpty();
  }

  @Test
  @DisplayName(
      "Q-BC08-P12 unreadable files -> FeedUnreadableException: not UTF-8, empty, duplicate header name, blank header name")
  void unreadable() {
    byte[] latin1 = "job_id,title\r\nR-1,Café\r\n".getBytes(StandardCharsets.ISO_8859_1);

    for (byte[] content :
        List.of(
            latin1,
            new byte[0],
            utf8("job_id,job_id\r\nR-1,R-2\r\n"),
            utf8("job_id,,title\r\nR-1,x,y\r\n"))) {
      assertThatThrownBy(() -> read(content)).isInstanceOf(FeedUnreadableException.class);
    }
  }
}
