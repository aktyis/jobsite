package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.bytes;
import static org.jobsite.employer.acceptance.support.FakeDocumentStore.MB;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.acceptance.support.FakeDocumentStore;
import org.jobsite.employer.application.command.AddCompanyImageCommand;
import org.jobsite.employer.application.command.RemoveCompanyImageCommand;
import org.jobsite.employer.application.command.SetLogoCommand;
import org.jobsite.employer.application.query.GetUploadRulesQuery;
import org.jobsite.employer.application.query.UploadRulesDto;
import org.jobsite.employer.contracts.events.EmployerProfileUpdated;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.policy.UploadRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S4 — logo, images and upload rules (INV-14, AC-19, AC-20, G-XQ-21). */
@Tag("BC-05")
class MediaAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  private Result<DocumentId> setLogo(Registered r, String type, long size) {
    return h.bus.send(
        new SetLogoCommand(r.employerId(), "logo", type, size, bytes(8), r.ownerActor()));
  }

  private Result<DocumentId> addImage(Registered r, String type, long size) {
    return h.bus.send(
        new AddCompanyImageCommand(r.employerId(), "image", type, size, bytes(8), r.ownerActor()));
  }

  @Test
  @DisplayName(
      "T-BC05-A13 AC-BC05-19 AC-BC05-20 SetLogo PNG 1 MB on an employer with an old logo: new logo stored with purpose LOGO for E, old one deleted, #21c [\"logo\"]")
  void replaceLogo() {
    Registered r = h.givenActive("C-1001");
    DocumentId old = assertSuccess(setLogo(r, "image/png", MB));
    h.events.clear();

    DocumentId fresh = assertSuccess(setLogo(r, "image/png", MB));

    List<FakeDocumentStore.Stored> stored = h.documents.stored();
    assertThat(stored).hasSize(2);
    assertThat(stored)
        .allSatisfy(s -> {
          assertThat(s.purpose()).isEqualTo(CompanyFilePurpose.LOGO);
          assertThat(s.owner()).isEqualTo(r.employerId());
        });
    assertThat(stored.get(1).id()).isEqualTo(fresh);
    assertThat(h.documents.deleted()).containsExactly(old);
    assertThat(h.events(EmployerProfileUpdated.class, r.employerId()))
        .containsExactly(new EmployerProfileUpdated(r.employerId(), List.of("logo")));
    assertThat(
            h.publicProfileReader.findPublicProfile(r.employerId()).orElseThrow().logoDocumentId())
        .isEqualTo(fresh);
  }

  @Test
  @DisplayName(
      "AC-BC05-19 type/size violations against the BC-03 rules: GIF -> EMPLOYER_UNSUPPORTED_FILE_TYPE, PNG 3 MB -> EMPLOYER_FILE_TOO_LARGE; nothing stored, no event")
  void typeAndSizeViolations() {
    Registered r = h.givenActive("C-1002");
    h.events.clear();

    assertFailure(setLogo(r, "image/gif", MB), Codes.UNSUPPORTED_FILE_TYPE, ErrorKind.VALIDATION);
    assertFailure(setLogo(r, "image/png", 3 * MB), Codes.FILE_TOO_LARGE, ErrorKind.VALIDATION);
    assertFailure(addImage(r, "image/gif", MB), Codes.UNSUPPORTED_FILE_TYPE);
    assertFailure(addImage(r, "image/jpeg", 3 * MB), Codes.FILE_TOO_LARGE);

    assertThat(h.documents.stored()).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-19 INV-14 ten images are accepted (#21c [\"images\"] each); the 11th -> EMPLOYER_IMAGE_LIMIT and no 11th image remains stored")
  void imageLimit() {
    Registered r = h.givenActive("C-1003");
    h.events.clear();
    for (int i = 0; i < 10; i++) {
      assertSuccess(addImage(r, "image/png", MB));
    }

    assertFailure(addImage(r, "image/png", MB), Codes.IMAGE_LIMIT, ErrorKind.CONFLICT);

    assertThat(h.documents.live(CompanyFilePurpose.IMAGE)).hasSize(10);
    assertThat(
            h.publicProfileReader
                .findPublicProfile(r.employerId())
                .orElseThrow()
                .imageDocumentIds())
        .hasSize(10);
    List<EmployerProfileUpdated> updates = h.events(EmployerProfileUpdated.class, r.employerId());
    assertThat(updates).hasSize(10);
    assertThat(updates).allSatisfy(u -> assertThat(u.changedFields()).containsExactly("images"));
  }

  @Test
  @DisplayName(
      "AC-BC05-19 AC-BC05-20 RemoveCompanyImage removes and deletes the image, #21c [\"images\"]; an unknown image -> EMPLOYER_DOCUMENT_NOT_FOUND")
  void removeImage() {
    Registered r = h.givenActive("C-1004");
    DocumentId keep = assertSuccess(addImage(r, "image/png", MB));
    DocumentId drop = assertSuccess(addImage(r, "image/png", MB));
    h.events.clear();

    assertSuccess(h.bus.send(new RemoveCompanyImageCommand(r.employerId(), drop, r.ownerActor())));

    assertThat(h.documents.deleted()).containsExactly(drop);
    assertThat(
            h.publicProfileReader
                .findPublicProfile(r.employerId())
                .orElseThrow()
                .imageDocumentIds())
        .containsExactly(keep);
    assertThat(h.events(EmployerProfileUpdated.class, r.employerId()))
        .containsExactly(new EmployerProfileUpdated(r.employerId(), List.of("images")));
    assertFailure(
        h.bus.send(
            new RemoveCompanyImageCommand(
                r.employerId(), new DocumentId(UUID.randomUUID()), r.ownerActor())),
        Codes.DOCUMENT_NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "package §9.2 a BC-03 outage while storing -> EMPLOYER_DOCUMENT_STORE_UNAVAILABLE; logo unchanged, no event")
  void storeUnavailable() {
    Registered r = h.givenActive("C-1005");
    h.events.clear();
    h.documents.failNextStore(Error.unavailable(Codes.DOCUMENT_STORE_UNAVAILABLE, "down"));

    assertFailure(
        setLogo(r, "image/png", MB), Codes.DOCUMENT_STORE_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertThat(
            h.publicProfileReader.findPublicProfile(r.employerId()).orElseThrow().logoDocumentId())
        .isNull();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-32 a RECRUITER cannot set the logo or add/remove images (EMPLOYER_NOT_OWNER); nothing stored")
  void recruiterCannotManageMedia() {
    Registered r = h.givenActive("C-1006");
    var recruiter = TestActors.employerRecruiter(h.givenMember(r, MembershipRole.RECRUITER));

    assertFailure(
        h.bus.send(new SetLogoCommand(r.employerId(), "l", "image/png", MB, bytes(8), recruiter)),
        Codes.NOT_OWNER,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(
            new AddCompanyImageCommand(r.employerId(), "i", "image/png", MB, bytes(8), recruiter)),
        Codes.NOT_OWNER);
    assertThat(h.documents.stored()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A26 AC-BC05-19 GetUploadRules returns exactly the values of DocumentStore.uploadRules (BC-03) + maxImages 10, no local constants")
  void uploadRulesFromBc03() {
    UploadRules logo = new UploadRules(List.of("image/png"), 1_234_567);
    UploadRules image = new UploadRules(List.of("image/jpeg"), 2_345_678);
    UploadRules document = new UploadRules(List.of("application/pdf"), 3_456_789);
    h.documents.rules(CompanyFilePurpose.LOGO, logo);
    h.documents.rules(CompanyFilePurpose.IMAGE, image);
    h.documents.rules(CompanyFilePurpose.DOCUMENT, document);

    UploadRulesDto dto = assertSuccess(h.bus.ask(new GetUploadRulesQuery()));

    assertThat(dto.logo()).isEqualTo(new UploadRulesDto.Rule(List.of("image/png"), 1_234_567));
    assertThat(dto.image()).isEqualTo(new UploadRulesDto.Rule(List.of("image/jpeg"), 2_345_678));
    assertThat(dto.document())
        .isEqualTo(new UploadRulesDto.Rule(List.of("application/pdf"), 3_456_789));
    assertThat(dto.maxImages()).isEqualTo(10);
  }

  @Test
  @DisplayName(
      "AC-BC05-19 the handler applies the BC-03 rules it reads (changed BC-03 limit -> a 1 MB PNG logo is too large)")
  void rulesComeFromBc03() {
    Registered r = h.givenActive("C-1007");
    h.documents.rules(CompanyFilePurpose.LOGO, new UploadRules(List.of("image/png"), 500_000));

    assertFailure(setLogo(r, "image/png", MB), Codes.FILE_TOO_LARGE);
  }
}
