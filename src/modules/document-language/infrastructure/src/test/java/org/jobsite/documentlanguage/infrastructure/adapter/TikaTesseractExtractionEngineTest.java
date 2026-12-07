package org.jobsite.documentlanguage.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.ExtractionMethod;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Tag("BC-03")
class TikaTesseractExtractionEngineTest {

  private static final String PDF = "application/pdf";
  private static final String DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

  /** Engine whose OCR pass is recorded instead of calling Tesseract. */
  private static final class RecordingOcr extends TikaTesseractExtractionEngine {
    int ocrCalls;

    RecordingOcr(int maxPages) {
      super(true, "eng", maxPages, Duration.ofSeconds(5));
    }

    @Override
    String ocr(byte[] bytes, String contentType) {
      ocrCalls++;
      return "ocr text";
    }
  }

  @Test
  @DisplayName("B1: an image-only PDF above the OCR page cap is EXTRACTION_FAILED without OCR")
  @Timeout(30)
  void pageCap() throws IOException {
    RecordingOcr engine = new RecordingOcr(3);

    Result<ExtractedText> r = engine.extract(in(imagePdf(4)), PDF);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
    assertThat(engine.ocrCalls).isZero();
  }

  @Test
  @DisplayName("B1: an image-only PDF at the cap goes to the OCR pass")
  @Timeout(30)
  void atCapReachesOcr() throws IOException {
    RecordingOcr engine = new RecordingOcr(3);

    Result<ExtractedText> r = engine.extract(in(imagePdf(3)), PDF);

    assertThat(engine.ocrCalls).isEqualTo(1);
    assertThat(r.value().text()).isEqualTo("ocr text");
    assertThat(r.value().method()).isEqualTo(ExtractionMethod.OCR);
  }

  @Test
  @DisplayName("B1: default cap is 10 pages; 11 pages are refused, 10 go to OCR")
  @Timeout(30)
  void defaultPageCap() throws IOException {
    RecordingOcr engine = new RecordingOcr(TikaTesseractExtractionEngine.DEFAULT_OCR_MAX_PAGES);

    assertThat(engine.extract(in(imagePdf(11)), PDF).error().code())
        .isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
    assertThat(engine.ocrCalls).isZero();
    assertThat(engine.extract(in(imagePdf(10)), PDF).isSuccess()).isTrue();
    assertThat(engine.ocrCalls).isEqualTo(1);
  }

  @Test
  @DisplayName("an image is OCRed without a page check")
  void imageGoesToOcr() throws IOException {
    RecordingOcr engine = new RecordingOcr(1);
    ByteArrayOutputStream png = new ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png", png);

    Result<ExtractedText> r = engine.extract(in(png.toByteArray()), "image/png");

    assertThat(engine.ocrCalls).isEqualTo(1);
    assertThat(r.value().method()).isEqualTo(ExtractionMethod.OCR);
  }

  @Test
  @DisplayName(
      "without OCR an image-only PDF yields empty native text (handler: EXTRACTION_FAILED)")
  @Timeout(30)
  void noOcr() throws IOException {
    TikaTesseractExtractionEngine engine = new TikaTesseractExtractionEngine(false, "eng");

    Result<ExtractedText> r = engine.extract(in(imagePdf(11)), PDF);

    assertThat(r.value().text()).isEmpty();
    assertThat(r.value().method()).isEqualTo(ExtractionMethod.NATIVE);
  }

  @Test
  @DisplayName("plain text is extracted natively")
  void plainText() {
    TikaTesseractExtractionEngine engine = new TikaTesseractExtractionEngine(true, "eng");

    Result<ExtractedText> r =
        engine.extract(
            in("  Senior Java developer  ".getBytes(StandardCharsets.UTF_8)), "text/plain");

    assertThat(r.value().text()).isEqualTo("Senior Java developer");
    assertThat(r.value().method()).isEqualTo(ExtractionMethod.NATIVE);
  }

  @Test
  @DisplayName("S1: a DOCX with a high-ratio (zip bomb) entry is EXTRACTION_FAILED quickly")
  @Timeout(30)
  void zipBomb() throws IOException {
    TikaTesseractExtractionEngine engine = new TikaTesseractExtractionEngine(false, "eng");

    Result<ExtractedText> r = engine.extract(in(bombDocx(30 * 1024 * 1024)), DOCX);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
  }

  @Test
  @DisplayName("a broken input stream is EXTRACTION_FAILED, not an exception")
  void brokenStream() {
    TikaTesseractExtractionEngine engine = new TikaTesseractExtractionEngine(false, "eng");
    InputStream broken =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("boom");
          }
        };

    assertThat(engine.extract(broken, PDF).error().code())
        .isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
  }

  @Test
  @DisplayName("invalid limits are refused at construction")
  void limits() {
    assertThatThrownBy(
            () -> new TikaTesseractExtractionEngine(true, "eng", 0, Duration.ofSeconds(1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TikaTesseractExtractionEngine(true, "eng", 1, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static InputStream in(byte[] bytes) {
    return new ByteArrayInputStream(bytes);
  }

  /** A PDF of {@code pages} pages, each holding one small image and no text. */
  static byte[] imagePdf(int pages) throws IOException {
    try (PDDocument doc = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      BufferedImage img = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
      PDImageXObject image = LosslessFactory.createFromImage(doc, img);
      for (int i = 0; i < pages; i++) {
        PDPage page = new PDPage();
        doc.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
          cs.drawImage(image, 10, 10);
        }
      }
      doc.save(out);
      return out.toByteArray();
    }
  }

  /** A minimal DOCX whose document.xml inflates to {@code inflated} bytes of whitespace. */
  static byte[] bombDocx(int inflated) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
      zip.write(
          ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types"
                  + " xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                  + "<Default Extension=\"rels\""
                  + " ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                  + "<Override PartName=\"/word/document.xml\""
                  + " ContentType=\"application/vnd.openxmlformats-officedocument"
                  + ".wordprocessingml.document.main+xml\"/></Types>")
              .getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("_rels/.rels"));
      zip.write(
          ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships"
                  + " xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                  + "<Relationship Id=\"rId1\""
                  + " Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                  + "/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
              .getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("word/document.xml"));
      zip.write(
          ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document"
                  + " xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                  + "<w:body><w:p><w:r><w:t>")
              .getBytes(StandardCharsets.UTF_8));
      byte[] chunk = new byte[1024 * 1024];
      java.util.Arrays.fill(chunk, (byte) 'a');
      for (int i = 0; i < inflated / chunk.length; i++) {
        zip.write(chunk);
      }
      zip.write("</w:t></w:r></w:p></w:body></w:document>".getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    return out.toByteArray();
  }
}
