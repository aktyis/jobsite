package org.jobsite.documentlanguage.acceptance.support;

/** The BC-03 error codes, spelled exactly as in package §10 and §12. */
public final class Codes {

  public static final String UNSUPPORTED_FORMAT = "DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT";
  public static final String FILE_TOO_LARGE = "DOCUMENT_LANGUAGE_FILE_TOO_LARGE";
  public static final String EMPTY_FILE = "DOCUMENT_LANGUAGE_EMPTY_FILE";
  public static final String STORAGE_UNAVAILABLE = "DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE";
  public static final String NOT_FOUND = "DOCUMENT_LANGUAGE_NOT_FOUND";
  public static final String NOT_PUBLIC = "DOCUMENT_LANGUAGE_NOT_PUBLIC";
  public static final String EXTRACTION_FAILED = "DOCUMENT_LANGUAGE_EXTRACTION_FAILED";
  public static final String TEXT_TOO_LONG = "DOCUMENT_LANGUAGE_TEXT_TOO_LONG";
  public static final String SAME_LANGUAGE = "DOCUMENT_LANGUAGE_SAME_LANGUAGE";

  /** Retired by INV-BC03-09 / Appendix C-3: must never be returned. */
  public static final String TRANSLATION_UNAVAILABLE = "DOCUMENT_LANGUAGE_TRANSLATION_UNAVAILABLE";

  /** Detected content types of §5.3 (IANA names, as Tika reports them). */
  public static final String PDF = "application/pdf";

  public static final String DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  public static final String TXT = "text/plain";
  public static final String PNG = "image/png";
  public static final String JPEG = "image/jpeg";

  /** 1 MB = 1024 * 1024 bytes (Spring {@code DataSize} convention, Foundations §7.2). */
  public static final long MB = 1024L * 1024L;

  private Codes() {}
}
