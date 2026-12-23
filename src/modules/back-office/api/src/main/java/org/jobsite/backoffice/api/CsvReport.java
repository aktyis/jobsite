package org.jobsite.backoffice.api;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jobsite.backoffice.domain.model.ReportTable;

/** RFC 4180 rendering of a report: CRLF rows, quoted cells, a UTF-8 byte order mark. */
final class CsvReport {

  private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

  private static final java.util.regex.Pattern NUMBER =
      java.util.regex.Pattern.compile("[+-]?\\d+(\\.\\d+)?");

  private CsvReport() {}

  static byte[] render(ReportTable table) {
    StringBuilder out = new StringBuilder();
    row(out, table.columns());
    table.rows().forEach(r -> row(out, r));
    byte[] text = out.toString().getBytes(StandardCharsets.UTF_8);
    byte[] bytes = new byte[BOM.length + text.length];
    System.arraycopy(BOM, 0, bytes, 0, BOM.length);
    System.arraycopy(text, 0, bytes, BOM.length, text.length);
    return bytes;
  }

  private static void row(StringBuilder out, List<String> cells) {
    for (int i = 0; i < cells.size(); i++) {
      if (i > 0) {
        out.append(',');
      }
      out.append(cell(cells.get(i)));
    }
    out.append("\r\n");
  }

  /**
   * One cell: a leading {@code = + - @ TAB CR} would be run as a formula by a spreadsheet, so a
   * single quote goes in front (OWASP CSV injection); then RFC 4180 quoting.
   */
  static String cell(String value) {
    if (value == null) {
      return "";
    }
    if (!value.isEmpty()
        && "=+-@\t\r".indexOf(value.charAt(0)) >= 0
        && !NUMBER.matcher(value).matches()) {
      value = "'" + value;
    }
    boolean quote =
        value.indexOf(',') >= 0
            || value.indexOf('"') >= 0
            || value.indexOf('\n') >= 0
            || value.indexOf('\r') >= 0;
    return quote ? '"' + value.replace("\"", "\"\"") + '"' : value;
  }
}
