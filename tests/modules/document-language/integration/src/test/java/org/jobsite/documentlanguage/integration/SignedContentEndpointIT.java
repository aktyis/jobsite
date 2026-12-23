package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.integration.support.DocumentLanguageIntegrationTest;
import org.jobsite.documentlanguage.integration.support.RealFiles;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Slice S4 — HMAC signed URL and GET /api/v1/document-contents/{token} (local adapter, §12; INV-05;
 * AC-05). Q-BC03-PL-06: HMAC variant 200 → 410; the S3 variant is in {@code S3StorageIT}.
 * Q-BC03-PL-02 / P3-HTTP-STATUS: 410 is mapped locally by the DLS controller.
 */
class SignedContentEndpointIT extends DocumentLanguageIntegrationTest {

  private static final String CONTENTS = "/api/v1/document-contents/";

  private MockHttpServletResponse guestGet(String path) throws Exception {
    return mvc.perform(get(path)).andReturn().getResponse();
  }

  private DocumentId givenCv(byte[] pdf) {
    return givenStored(OwnerType.JOB_SEEKER, newOwner(), DocumentPurpose.CV, "cv-signed.pdf", pdf);
  }

  private static String path(SignedUrlView url) {
    String path = url.url().getRawPath();
    assertThat(path).startsWith(CONTENTS);
    return path;
  }

  @Test
  @DisplayName(
      "T-BC03-I03 AC-BC03-05 signedUrl → HTTP GET before expiry 200 with bytes + attachment, after expiry 410 DOCUMENT_LANGUAGE_SIGNED_URL_EXPIRED")
  void beforeAndAfterExpiry() throws Exception {
    byte[] pdf = RealFiles.textPdf("Signed CV");
    DocumentId id = givenCv(pdf);
    SignedUrlView url = assertSuccess(documentStore.signedUrl(id, Duration.ofSeconds(2)));
    String path = path(url);

    MockHttpServletResponse ok = guestGet(path);
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(200);
    assertThat(ok.getContentAsByteArray()).isEqualTo(pdf);
    assertThat(ok.getContentType()).startsWith("application/pdf");
    assertThat(ok.getHeader("Content-Disposition")).startsWith("attachment");
    assertThat(ok.getHeader("Content-Disposition")).doesNotContain("cv-signed");

    await(Duration.ofSeconds(10)).until(() -> guestGet(path).getStatus() == 410);
    assertProblem(guestGet(path), 410, "DOCUMENT_LANGUAGE_SIGNED_URL_EXPIRED");
  }

  @Test
  @DisplayName(
      "T-BC03-I03 AC-BC03-05 the URL contains neither the file name nor the storage key; TTL is capped at 15 min")
  void urlShapeAndCap() {
    UUID seeker = newOwner();
    DocumentId id =
        givenStored(
            OwnerType.JOB_SEEKER,
            seeker,
            DocumentPurpose.CV,
            "cv-ahmad.pdf",
            RealFiles.textPdf("x"));
    Instant before = Instant.now();

    SignedUrlView url = assertSuccess(documentStore.signedUrl(id, Duration.ofHours(1)));

    assertThat(url.url().toString()).doesNotContain("cv-ahmad").doesNotContain(seeker.toString());
    assertThat(url.expiresAt()).isBefore(before.plus(Duration.ofMinutes(15)).plusSeconds(5));
  }

  private static final String B64URL =
      "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

  /**
   * Alters one character in the middle of the token so that the decoded bytes always change: the
   * character's 6-bit base64url value gets its high bit flipped (e.g. 'A' <-> 'g'), which is never
   * one of the ignored trailing bits of the last character. Non-alphabet characters are skipped.
   */
  private static String tamperMiddle(String path) {
    int start = CONTENTS.length();
    char[] chars = path.toCharArray();
    for (int i = start + (chars.length - start) / 2; i < chars.length - 1; i++) {
      int v = B64URL.indexOf(chars[i]);
      if (v >= 0) {
        chars[i] = B64URL.charAt(v ^ 0x20);
        return new String(chars);
      }
    }
    throw new AssertionError("no base64url character in the middle of the token: " + path);
  }

  @Test
  @DisplayName("AC-BC03-05 an altered token → 403 DOCUMENT_LANGUAGE_SIGNED_URL_INVALID")
  void tamperedToken() throws Exception {
    DocumentId id = givenCv(RealFiles.textPdf("Tamper"));
    String path = path(assertSuccess(documentStore.signedUrl(id, Duration.ofMinutes(5))));
    String tampered = tamperMiddle(path);

    assertProblem(guestGet(tampered), 403, "DOCUMENT_LANGUAGE_SIGNED_URL_INVALID");
    assertProblem(guestGet(CONTENTS + "not-a-token"), 403, "DOCUMENT_LANGUAGE_SIGNED_URL_INVALID");
  }

  @Test
  @DisplayName(
      "AC-BC03-05 INV-BC03-04 a valid token of a document deleted afterwards → 404 DOCUMENT_LANGUAGE_NOT_FOUND")
  void deletedAfterSigning() throws Exception {
    DocumentId id = givenCv(RealFiles.textPdf("Deleted"));
    String path = path(assertSuccess(documentStore.signedUrl(id, Duration.ofMinutes(5))));

    assertSuccess(documentStore.delete(id));

    assertProblem(guestGet(path), 404, "DOCUMENT_LANGUAGE_NOT_FOUND");
  }
}
