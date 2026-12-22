package org.jobsite.system.support;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** A multi-line, real PDF CV (one text line per row) that BC-09's text extraction can read. */
public final class CvFiles {

  private CvFiles() {}

  /** A CV whose English section headings sit on their own lines (BC-09 rule-based model). */
  public static byte[] englishCv() {
    return pdfLines(
        "Skills",
        "Java, Spring Boot, PostgreSQL",
        "Experience",
        "Software developer at the Ramallah studio for the web team",
        "Education",
        "BSc Computer Science at the University of Birzeit",
        "This is the CV of a developer that is looking for a job in the field");
  }

  /** A one-page PDF 1.4, one {@code Tj} per line, Helvetica 12 (ASCII only, no parentheses). */
  public static byte[] pdfLines(String... lines) {
    StringBuilder text = new StringBuilder("BT /F1 12 Tf 72 740 Td 18 TL\n");
    for (String line : lines) {
      text.append('(').append(line.replaceAll("[()\\\\]", "")).append(") Tj T*\n");
    }
    text.append("ET");
    String stream = text.toString();
    List<String> objects = new ArrayList<>();
    objects.add("<< /Type /Catalog /Pages 2 0 R >>");
    objects.add("<< /Type /Pages /Kids [3 0 R] /Count 1 >>");
    objects.add(
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R"
            + " /Resources << /Font << /F1 5 0 R >> >> >>");
    objects.add(
        "<< /Length "
            + stream.getBytes(StandardCharsets.US_ASCII).length
            + " >>\nstream\n"
            + stream
            + "\nendstream");
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
    StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
    List<Integer> offsets = new ArrayList<>();
    for (int i = 0; i < objects.size(); i++) {
      offsets.add(pdf.length());
      pdf.append(i + 1).append(" 0 obj\n").append(objects.get(i)).append("\nendobj\n");
    }
    int xref = pdf.length();
    pdf.append("xref\n0 ").append(objects.size() + 1).append("\n0000000000 65535 f \n");
    for (int offset : offsets) {
      pdf.append(String.format("%010d 00000 n \n", offset));
    }
    pdf.append("trailer\n<< /Size ")
        .append(objects.size() + 1)
        .append(" /Root 1 0 R >>\nstartxref\n")
        .append(xref)
        .append("\n%%EOF\n");
    return pdf.toString().getBytes(StandardCharsets.US_ASCII);
  }
}
