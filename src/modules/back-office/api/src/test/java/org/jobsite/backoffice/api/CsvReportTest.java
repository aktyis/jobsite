package org.jobsite.backoffice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jobsite.backoffice.domain.model.ReportTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CsvReportTest {

  @Test
  @DisplayName("RFC 4180: byte order mark, CRLF rows, quoting with doubled quotes")
  void render() {
    ReportTable table =
        new ReportTable(
            List.of("term", "count"),
            List.of(List.of("nurse, \"night\"", "40"), List.of("plain", "2")));

    byte[] bytes = CsvReport.render(table);

    assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
    assertThat(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8))
        .isEqualTo("term,count\r\n\"nurse, \"\"night\"\"\",40\r\nplain,2\r\n");
  }

  @Test
  @DisplayName("null is empty; a line break is quoted")
  void cells() {
    assertThat(CsvReport.cell(null)).isEmpty();
    assertThat(CsvReport.cell("a\nb")).isEqualTo("\"a\nb\"");
    assertThat(CsvReport.cell("a\rb")).isEqualTo("\"a\rb\"");
    assertThat(CsvReport.cell("x")).isEqualTo("x");
  }
}
