package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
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
import org.xml.sax.SAXException;

/**
 * Tika for PDF/DOCX/TXT and, when enabled, Tesseract {@code ara+eng} for images and image-only PDFs
 * (package §5.1, BC03-Q03; Q-BC03-PL-04). Native extraction runs first without OCR; OCR runs only
 * when that gives no text. With OCR disabled (adapter {@code tika}, or Tesseract missing) an image
 * yields empty text, which the handler reports as {@code EXTRACTION_FAILED}. Text is never logged.
 */
public class TikaTesseractExtractionEngine implements TextExtractionEngine {

  /** Upper bound of extracted characters (a 5 MB file never needs more). */
  private static final int MAX_CHARS = 10_000_000;

  private final Parser parser = new AutoDetectParser();
  private final boolean ocrEnabled;
  private final String ocrLanguages;

  public TikaTesseractExtractionEngine(boolean ocrEnabled, String ocrLanguages) {
    this.ocrEnabled = ocrEnabled;
    this.ocrLanguages = ocrLanguages;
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
      throw new UncheckedIOException(e);
    }
    try {
      String nativeText = parse(bytes, contentType, false);
      if (!nativeText.isBlank()) {
        return Result.success(new ExtractedText(nativeText.strip(), ExtractionMethod.NATIVE));
      }
      if (ocrEnabled && ocrCandidate(contentType)) {
        String ocr = parse(bytes, contentType, true);
        return Result.success(new ExtractedText(ocr.strip(), ExtractionMethod.OCR));
      }
      return Result.success(new ExtractedText("", ExtractionMethod.NATIVE));
    } catch (IOException | SAXException | TikaException e) {
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    }
  }

  private static boolean ocrCandidate(String contentType) {
    return contentType.startsWith("image/") || contentType.equals("application/pdf");
  }

  private String parse(byte[] bytes, String contentType, boolean ocr)
      throws IOException, SAXException, TikaException {
    ParseContext context = new ParseContext();
    TesseractOCRConfig tesseract = new TesseractOCRConfig();
    tesseract.setSkipOcr(!ocr);
    if (ocr) {
      tesseract.setLanguage(ocrLanguages);
    }
    context.set(TesseractOCRConfig.class, tesseract);
    PDFParserConfig pdf = new PDFParserConfig();
    pdf.setOcrStrategy(
        ocr ? PDFParserConfig.OCR_STRATEGY.OCR_ONLY : PDFParserConfig.OCR_STRATEGY.NO_OCR);
    context.set(PDFParserConfig.class, pdf);
    context.set(Parser.class, parser);
    Metadata metadata = new Metadata();
    metadata.set(Metadata.CONTENT_TYPE, contentType);
    BodyContentHandler handler = new BodyContentHandler(MAX_CHARS);
    try (InputStream in = new ByteArrayInputStream(bytes)) {
      parser.parse(in, handler, metadata, context);
    }
    return handler.toString();
  }
}
