package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.service.CsvDocument;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill test T5 (build/reviews/BC-02.mutation.md): limits and RFC 4180 edges of the import
 * format (BC02-Q04: UTF-8, header row, RFC 4180 quoting, at most 5 MB and 10,000 rows).
 */
@Tag("BC-02")
class CsvParserEdgeMutationTest {

  private static final int FIVE_MB = 5 * 1024 * 1024;

  private final TaxonomyCsvParser parser = new TaxonomyCsvParser();

  private Result<CsvDocument> parse(String csv) {
    return parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
  }

  private static String ofExactBytes(int size) {
    String prefix = "code,label\nA,";
    String suffix = "\n";
    return prefix + "x".repeat(size - prefix.length() - suffix.length()) + suffix;
  }

  private static String rows(int count) {
    return IntStream.rangeClosed(1, count)
        .mapToObj(i -> "C-" + i + ",label " + i)
        .collect(Collectors.joining("\n", "code,label\n", "\n"));
  }

  @Test
  @DisplayName("T5 BC02-Q04 a file of exactly 5 MB (5,242,880 bytes) is accepted")
  void exactlyFiveMegabytes() {
    String csv = ofExactBytes(FIVE_MB);
    assertThat(csv.getBytes(StandardCharsets.UTF_8)).hasSize(FIVE_MB);

    CsvDocument doc = assertSuccess(parse(csv));

    assertThat(doc.records())
        .singleElement()
        .satisfies(r -> assertThat(r.get("code")).isEqualTo("A"));
  }

  @Test
  @DisplayName("T5 BC02-Q04 a file of 5 MB + 1 byte fails TAXONOMY_CSV_TOO_LARGE")
  void oneByteOverFiveMegabytes() {
    assertFailure(parse(ofExactBytes(FIVE_MB + 1)), "TAXONOMY_CSV_TOO_LARGE");
  }

  @Test
  @DisplayName("T5 BC02-Q04 a header plus exactly 10,000 rows gives 10,000 records")
  void exactlyTenThousandRows() {
    CsvDocument doc = assertSuccess(parse(rows(10_000)));

    assertThat(doc.records()).hasSize(10_000);
    assertThat(doc.records().get(9_999).get("code")).isEqualTo("C-10000");
  }

  @Test
  @DisplayName("T5 BC02-Q04 a header plus 10,001 rows fails TAXONOMY_CSV_TOO_LARGE")
  void tenThousandAndOneRows() {
    assertFailure(parse(rows(10_001)), "TAXONOMY_CSV_TOO_LARGE");
  }

  @Test
  @DisplayName("T5 RFC 4180 a final record without a trailing line break is kept")
  void lastRecordWithoutLineBreak() {
    CsvDocument doc = assertSuccess(parse("code,label\nA,first\nB,second"));

    assertThat(doc.records())
        .extracting(r -> r.get("code") + "=" + r.get("label"))
        .containsExactly("A=first", "B=second");
  }

  @Test
  @DisplayName(
      "T5 RFC 4180 a doubled quote inside a quoted field is one quote (\"a\"\"b\" is a\"b)")
  void escapedQuote() {
    CsvDocument doc = assertSuccess(parse("code,label\nA,\"a\"\"b\"\n"));

    assertThat(doc.records())
        .singleElement()
        .satisfies(r -> assertThat(r.get("label")).isEqualTo("a\"b"));
  }

  @Test
  @DisplayName("T5 RFC 4180 a quoted last field that closes at end of file is parsed")
  void quotedFieldClosingAtEof() {
    CsvDocument doc = assertSuccess(parse("code,label\nA,\"x, y\""));

    assertThat(doc.records())
        .singleElement()
        .satisfies(r -> assertThat(r.get("label")).isEqualTo("x, y"));
  }

  @Test
  @DisplayName("T5 P3-BC02-S4 a cell that is only an apostrophe does not break the parse")
  void loneApostropheCell() {
    CsvDocument doc = assertSuccess(parse("code,label\nA,'\nB,ok\n"));

    assertThat(doc.records()).extracting(r -> r.get("code")).containsExactly("A", "B");
  }
}
