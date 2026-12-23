package org.jobsite.backoffice.acceptance.support;

import java.net.URI;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.backoffice.domain.model.VerificationDocument;
import org.jobsite.backoffice.domain.port.VerificationOfficerPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * BC-05 officer commands and verification reader as seen by BC-14.
 *
 * <p>Fixture rule (slice plan S3, consequence of the stale-#21b guard A47): {@link #findOpenCase}
 * returns an open case for EVERY employer unless a test says otherwise with {@link
 * #noOpenCase(EmployerId)}, so the package cases that deliver #21b (A04, A05, A06, A29, A42, A43,
 * I05) stay valid.
 */
public final class FakeVerificationOfficerPort extends FakePort implements VerificationOfficerPort {

  /**
   * The signed URL of every document carries this credential-like token (it must never be logged).
   */
  public static final String URL_TOKEN = "sig=SIGNED-URL-SECRET-4711";

  private final Set<EmployerId> closed = new HashSet<>();

  FakeVerificationOfficerPort(CallLog log) {
    super("verification", log);
  }

  /** From now on BC-05 has no open verification case for the employer. */
  public void noOpenCase(EmployerId employer) {
    closed.add(employer);
  }

  public static URI urlOf(DocumentId document) {
    return URI.create("https://files.example/doc/" + document.value() + "?" + URL_TOKEN);
  }

  /** The case {@link #findOpenCase} returns for the employer. */
  public static VerificationCase openCase(EmployerId employer, DocumentId... documents) {
    List<VerificationDocument> docs =
        java.util.Arrays.stream(documents)
            .map(d ->
                new VerificationDocument(
                    d,
                    "COMMERCIAL_REGISTER",
                    "register.pdf",
                    Instant.parse("2026-12-01T08:00:00Z")))
            .toList();
    return new VerificationCase(
        employer,
        "MANUAL_REVIEW",
        "Acme Co",
        "CID-1",
        "REG-77",
        "VAT-88",
        "owner@acme.example",
        "+970500000000",
        docs,
        Instant.parse("2026-12-01T08:00:00Z"));
  }

  @Override
  public Result<Void> approve(EmployerId id, UserAccountId officer) {
    return call("approve", id, id, officer);
  }

  @Override
  public Result<Void> reject(EmployerId id, UserAccountId officer, String reason) {
    return call("reject", id, id, officer, reason);
  }

  @Override
  public Result<Void> markContacted(EmployerId id, UserAccountId officer, String note) {
    return call("markContacted", id, id, officer, note);
  }

  @Override
  public Result<Void> returnToManualReview(EmployerId id, UserAccountId officer) {
    return call("returnToManualReview", id, id, officer);
  }

  @Override
  public Result<Optional<VerificationCase>> findOpenCase(EmployerId id) {
    return call(
        "findOpenCase",
        id,
        () ->
            closed.contains(id)
                ? Optional.empty()
                : Optional.of(openCase(id, new DocumentId(id.value()))),
        id);
  }

  @Override
  public Result<URI> documentUrl(EmployerId id, DocumentId documentId, UserAccountId officer) {
    return call("documentUrl", documentId, () -> urlOf(documentId), id, documentId, officer);
  }
}
