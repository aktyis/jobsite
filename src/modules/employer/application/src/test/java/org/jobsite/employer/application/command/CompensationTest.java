package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.SignedUrl;
import org.jobsite.employer.domain.policy.UploadRules;
import org.jobsite.employer.domain.port.DocumentStore;
import org.junit.jupiter.api.Test;

/** INV-17 / Q-BC05-P18: a save that throws still runs the IAM and media compensation. */
class CompensationTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Iam iam = new Fixtures.Iam();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final UserAccountId owner = new UserAccountId(UUID.randomUUID());
  private final Employer employer = employers.put(Fixtures.activeEmployer(owner, "C-K1"));
  private final RuntimeException clash = new IllegalStateException("version clash");

  /** Stores everything; records deletions. */
  static final class Store implements DocumentStore {
    final List<DocumentId> stored = new ArrayList<>();
    final List<DocumentId> deleted = new ArrayList<>();

    @Override
    public Result<DocumentId> store(
        EmployerId owner,
        CompanyFilePurpose purpose,
        String fileName,
        String contentType,
        InputStream content,
        long sizeBytes) {
      DocumentId id = new DocumentId(UUID.randomUUID());
      stored.add(id);
      return Result.success(id);
    }

    @Override
    public Result<SignedUrl> signedUrl(DocumentId id, Duration ttl) {
      return Result.success(new SignedUrl(URI.create("https://dls.test/" + id.value()), null));
    }

    @Override
    public Result<URI> publicUrl(DocumentId id) {
      return Result.success(URI.create("https://dls.test/p/" + id.value()));
    }

    @Override
    public Result<Void> delete(DocumentId id) {
      deleted.add(id);
      return Result.success();
    }

    @Override
    public UploadRules uploadRules(CompanyFilePurpose purpose) {
      return new UploadRules(List.of("image/png", "application/pdf"), 1024);
    }
  }

  @Test
  void addMemberRevokesTheIamRoleWhenTheSaveThrows() {
    employers.throwOnSave = clash;
    UserAccountId u = new UserAccountId(UUID.randomUUID());

    assertThatThrownBy(() ->
            new AddMemberHandler(employers, iam, clock)
                .handle(
                    new AddMemberCommand(
                        employer.id(),
                        u,
                        MembershipRole.RECRUITER,
                        TestActors.employerOwner(owner))))
        .isSameAs(clash);

    assertThat(iam.calls).containsExactly("grant:RECRUITER", "revoke:RECRUITER");
  }

  @Test
  void removeMemberGrantsTheIamRoleBackWhenTheSaveThrows() {
    UserAccountId recruiter = new UserAccountId(UUID.randomUUID());
    employer.addMember(recruiter, MembershipRole.RECRUITER, owner, Fixtures.T0);
    employers.throwOnSave = clash;

    assertThatThrownBy(() ->
            new RemoveMemberHandler(employers, iam, clock)
                .handle(
                    new RemoveMemberCommand(
                        employer.id(), recruiter, TestActors.employerOwner(owner))))
        .isSameAs(clash);

    assertThat(iam.calls).containsExactly("revoke:RECRUITER", "grant:RECRUITER");
  }

  @Test
  void uploadDeletesTheNewFileWhenTheSaveThrows() {
    Store store = new Store();
    employers.throwOnSave = clash;

    assertThatThrownBy(() ->
            new UploadCompanyDocumentHandler(employers, store, new RecordingEventPublisher(), clock)
                .handle(
                    new UploadCompanyDocumentCommand(
                        employer.id(),
                        CompanyDocumentType.OTHER,
                        "Certificate",
                        "application/pdf",
                        10,
                        new ByteArrayInputStream(new byte[10]),
                        TestActors.employerOwner(owner))))
        .isSameAs(clash);

    assertThat(store.stored).hasSize(1);
    assertThat(store.deleted).isEqualTo(store.stored);
  }

  @Test
  void logoUploadDeletesTheNewFileWhenTheSaveFailsAndKeepsTheOldLogo() {
    Store store = new Store();
    SetLogoHandler handler =
        new SetLogoHandler(employers, store, new RecordingEventPublisher(), clock);
    DocumentId first =
        handler
            .handle(
                new SetLogoCommand(
                    employer.id(),
                    "a.png",
                    "image/png",
                    10,
                    new ByteArrayInputStream(new byte[10]),
                    TestActors.employerOwner(owner)))
            .value();
    employers.throwOnSave = clash;

    assertThatThrownBy(() ->
            handler.handle(
                new SetLogoCommand(
                    employer.id(),
                    "b.png",
                    "image/png",
                    10,
                    new ByteArrayInputStream(new byte[10]),
                    TestActors.employerOwner(owner))))
        .isSameAs(clash);

    assertThat(store.deleted).containsExactly(store.stored.get(1));
    assertThat(store.deleted).doesNotContain(first);
  }
}
