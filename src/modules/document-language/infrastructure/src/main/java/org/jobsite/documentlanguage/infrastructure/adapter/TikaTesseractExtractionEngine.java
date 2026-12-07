package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.tika.exception.TikaException;
import org.apache.tika.extractor.EmbeddedDocumentExtractor;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.PagedText;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ocr.TesseractOCRConfig;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.ExtractionMethod;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

/**
 * Tika for PDF/DOCX/TXT and, when enabled, Tesseract {@code ara+eng} for images and image-only PDFs
 * (package §5.1, BC03-Q03; Q-BC03-PL-04). Native extraction runs first without OCR; OCR runs only
 * when that gives no text. With OCR disabled (adapter {@code tika}, or Tesseract missing) an image
 * yields empty text, which the handler reports as {@code EXTRACTION_FAILED}. Text is never logged.
 *
 * <p>Bounds (P3-BC03-B1, code review B1/S1): a PDF with more than {@code ocrMaxPages} pages is
 * never OCRed ({@code EXTRACTION_FAILED}); every Tesseract call has an explicit timeout; embedded
 * documents (attachments, OLE/zip parts) are never parsed; zip entries are capped; at most {@link
 * #MAX_CHARS} characters are collected. The wall-clock budget of a whole call is enforced by {@link
 * BoundedExtractionEngine}.
 */
public class TikaTesseractExtractionEngine implements TextExtractionEngine {

  /** Upper bound of extracted characters (a 5 MB CV never needs more; translation caps at 20 k). */
  static final int MAX_CHARS = 1_000_000;

  /** Largest uncompressed OOXML zip entry POI will inflate. */
  static final long MAX_ZIP_ENTRY_BYTES = 50L * 1024 * 1024;

  public static final int DEFAULT_OCR_MAX_PAGES = 10;
  public static final Duration DEFAULT_OCR_TIMEOUT = Duration.ofSeconds(30);

  static {
    ZipSecureFile.setMaxEntrySize(MAX_ZIP_ENTRY_BYTES);
  }

  private final Parser parser = new AutoDetectParser();
  private final boolean ocrEnabled;
  private final String ocrLanguages;
  private final int ocrMaxPages;
  private final int ocrTimeoutSeconds;

  public TikaTesseractExtractionEngine(boolean ocrEnabled, String ocrLanguages) {
    this(ocrEnabled, ocrLanguages, DEFAULT_OCR_MAX_PAGES, DEFAULT_OCR_TIMEOUT);
  }

  public TikaTesseractExtractionEngine(
      boolean ocrEnabled, String ocrLanguages, int ocrMaxPages, Duration ocrTimeout) {
    if (ocrMaxPages < 1) {
      throw new IllegalArgumentException("ocrMaxPages must be positive");
    }
    if (ocrTimeout.toSeconds() < 1) {
      throw new IllegalArgumentException("ocrTimeout must be at least one second");
    }
    this.ocrEnabled = ocrEnabled;
    this.ocrLanguages = ocrLanguages;
    this.ocrMaxPages = ocrMaxPages;
    this.ocrTimeoutSeconds = Math.toIntExact(ocrTimeout.toSeconds());
  }

  public boolean ocrEnabled() {
    return ocrEnabled;
  }

  @Override
  public Result<ExtractedText> extract(InputStream content, String contentType) {
    byte[] bytes;
    try (content) {
      bytes = content.readAllBytes();
    } catch (IOException e) {
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    }
    try {
      Metadata metadata = new Metadata();
      String nativeText = parse(bytes, contentType, false, metadata);
      if (!nativeText.isBlank()) {
        return Result.success(new ExtractedText(nativeText.strip(), ExtractionMethod.NATIVE));
      }
      if (ocrEnabled && ocrCandidate(contentType)) {
        if (contentType.equals("application/pdf") && tooManyPagesForOcr(metadata)) {
          return Result.failure(DocumentLanguageErrors.extractionFailed());
        }
        String ocr = ocr(bytes, contentType);
        return Result.success(new ExtractedText(ocr.strip(), ExtractionMethod.OCR));
      }
      return Result.success(new ExtractedText("", ExtractionMethod.NATIVE));
    } catch (IOException | SAXException | TikaException | RuntimeException e) {
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    }
  }

  /** Page count from the native pass; a PDF without a page count is refused too (fail closed). */
  private boolean tooManyPagesForOcr(Metadata nativeMetadata) {
    Integer pages = nativeMetadata.getInt(PagedText.N_PAGES);
    return pages == null || pages > ocrMaxPages;
  }

  /** The OCR pass (Tesseract through Tika); package-private seam for the page-cap unit test. */
  String ocr(byte[] bytes, String contentType) throws IOException, SAXException, TikaException {
    return parse(bytes, contentType, true, new Metadata());
  }

  private static boolean ocrCandidate(String contentType) {
    return contentType.startsWith("image/") || contentType.equals("application/pdf");
  }

  private String parse(byte[] bytes, String contentType, boolean ocr, Metadata metadata)
      throws IOException, SAXException, TikaException {
    ParseContext context = new ParseContext();
    TesseractOCRConfig tesseract = new TesseractOCRConfig();
    tesseract.setSkipOcr(!ocr);
    tesseract.setTimeoutSeconds(ocrTimeoutSeconds);
    if (ocr) {
      tesseract.setLanguage(ocrLanguages);
    }
    context.set(TesseractOCRConfig.class, tesseract);
    PDFParserConfig pdf = new PDFParserConfig();
    pdf.setOcrStrategy(
        ocr ? PDFParserConfig.OCR_STRATEGY.OCR_ONLY : PDFParserConfig.OCR_STRATEGY.NO_OCR);
    context.set(PDFParserConfig.class, pdf);
    if (ocr) {
      // The PDF parser looks up the OCR parser here for page OCR; embedded documents stay off.
      context.set(Parser.class, parser);
    }
    context.set(EmbeddedDocumentExtractor.class, NoEmbeddedDocuments.INSTANCE);
    metadata.set(Metadata.CONTENT_TYPE, contentType);
    BodyContentHandler handler = new BodyContentHandler(MAX_CHARS);
    try (InputStream in = new ByteArrayInputStream(bytes)) {
      parser.parse(in, handler, metadata, context);
    }
    return handler.toString();
  }

  /** Never descends into embedded documents (code review S1: no recursion, no nested zip bombs). */
  static final class NoEmbeddedDocuments implements EmbeddedDocumentExtractor {

    static final NoEmbeddedDocuments INSTANCE = new NoEmbeddedDocuments();

    @Override
    public boolean shouldParseEmbedded(Metadata metadata) {
      return false;
    }

    @Override
    public void parseEmbedded(
        InputStream stream, ContentHandler handler, Metadata metadata, boolean outputHtml) {
      // intentionally empty
    }
  }
}
