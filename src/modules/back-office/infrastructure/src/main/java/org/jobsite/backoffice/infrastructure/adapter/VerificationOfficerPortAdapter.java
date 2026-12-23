package org.jobsite.backoffice.infrastructure.adapter;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.backoffice.domain.model.VerificationDocument;
import org.jobsite.backoffice.domain.port.VerificationOfficerPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.springframework.beans.factory.ObjectProvider;

/** BC-05 verification decisions and reads (package 9.2). */
public final class VerificationOfficerPortAdapter implements VerificationOfficerPort {

  private final ObjectProvider<VerificationOfficerCommands> commands;
  private final ObjectProvider<EmployerVerificationReader> reader;

  public VerificationOfficerPortAdapter(
      ObjectProvider<VerificationOfficerCommands> commands,
      ObjectProvider<EmployerVerificationReader> reader) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  private static final String OWNER = "employer";

  @Override
  public Result<Void> approve(EmployerId id, UserAccountId officer) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).approve(id, officer));
  }

  @Override
  public Result<Void> reject(EmployerId id, UserAccountId officer, String reason) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).reject(id, officer, reason));
  }

  @Override
  public Result<Void> markContacted(EmployerId id, UserAccountId officer, String note) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).markContacted(id, officer, note));
  }

  @Override
  public Result<Void> returnToManualReview(EmployerId id, UserAccountId officer) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).returnToManualReview(id, officer));
  }

  @Override
  public Result<Optional<VerificationCase>> findOpenCase(EmployerId id) {
    return Upstream.read(
        OWNER,
        () -> Upstream.get(reader).findOpenCase(id).map(VerificationOfficerPortAdapter::map));
  }

  @Override
  public Result<URI> documentUrl(EmployerId id, DocumentId documentId, UserAccountId officer) {
    return Upstream.call(OWNER, () -> Upstream.get(reader).documentUrl(id, documentId, officer));
  }

  private static VerificationCase map(VerificationCaseView v) {
    List<VerificationDocument> documents =
        v.documents().stream()
            .map(d ->
                new VerificationDocument(d.documentId(), d.type(), d.displayName(), d.uploadedAt()))
            .toList();
    return new VerificationCase(
        v.employerId(),
        v.state(),
        v.companyName(),
        v.companyId(),
        v.registrationNumber(),
        v.vatNumber(),
        v.email(),
        v.mobile(),
        documents,
        v.openedAt());
  }
}
