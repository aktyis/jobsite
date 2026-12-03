package org.jobsite.documentlanguage.acceptance.support;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * File contents for the acceptance tests. Only the leading magic bytes matter to {@link
 * MagicBytesContentTypeDetector}; the rest is a readable marker so a leak in a log is easy to spot.
 */
public final class Fixtures {

  private static final byte[] PDF_MAGIC = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};
  private static final byte[] PNG_MAGIC = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
  private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

  private Fixtures() {}

  public static byte[] pdf(String marker) {
    return concat(PDF_MAGIC, utf8(marker));
  }

  public static byte[] docx(String marker) {
    return concat(ZIP_MAGIC, utf8(marker));
  }

  public static byte[] txt(String text) {
    return utf8(text);
  }

  public static byte[] png(String marker) {
    return concat(PNG_MAGIC, utf8(marker));
  }

  public static byte[] jpeg(String marker) {
    return concat(JPEG_MAGIC, utf8(marker));
  }

  /** A PDF of exactly {@code size} bytes (PDF magic, then filler). */
  public static byte[] pdfOfSize(long size) {
    byte[] bytes = new byte[Math.toIntExact(size)];
    System.arraycopy(PDF_MAGIC, 0, bytes, 0, PDF_MAGIC.length);
    for (int i = PDF_MAGIC.length; i < bytes.length; i++) {
      bytes[i] = 'x';
    }
    return bytes;
  }

  /** A PNG of exactly {@code size} bytes (PNG magic, then filler). */
  public static byte[] pngOfSize(long size) {
    byte[] bytes = new byte[Math.toIntExact(size)];
    System.arraycopy(PNG_MAGIC, 0, bytes, 0, PNG_MAGIC.length);
    return bytes;
  }

  /**
   * A generated PDF stream of {@code size} bytes that counts how many bytes were read from it, so a
   * test can prove that streaming stopped at the limit (T-BC03-A03).
   */
  public static CountingInputStream generatedPdf(long size) {
    return new CountingInputStream(PDF_MAGIC, size);
  }

  public static byte[] readAll(InputStream in) {
    try (in) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      in.transferTo(out);
      return out.toByteArray();
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  private static byte[] utf8(String s) {
    return s.getBytes(StandardCharsets.UTF_8);
  }

  private static byte[] concat(byte[] a, byte[] b) {
    byte[] out = new byte[a.length + b.length];
    System.arraycopy(a, 0, out, 0, a.length);
    System.arraycopy(b, 0, out, a.length, b.length);
    return out;
  }
}
