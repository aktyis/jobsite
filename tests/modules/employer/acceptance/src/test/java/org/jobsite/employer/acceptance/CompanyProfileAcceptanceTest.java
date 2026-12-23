package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.bytes;
import static org.jobsite.employer.acceptance.support.EmployerHarness.url;
import static org.jobsite.employer.acceptance.support.FakeDocumentStore.MB;
import static org.jobsite.employer.acceptance.support.FakeDocumentStore.publicUrlOf;
import static org.jobsite.employer.acceptance.support.FakeTaxonomyReader.INDUSTRY;
import static org.jobsite.employer.acceptance.support.FakeTaxonomyReader.OTHER_INDUSTRY;
import static org.jobsite.employer.acceptance.support.FakeTaxonomyReader.SIZE;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.command.AddCompanyImageCommand;
import org.jobsite.employer.application.command.CompleteRegistrationStep2Command;
import org.jobsite.employer.application.command.SetLogoCommand;
import org.jobsite.employer.application.command.UpdateCompanyProfileCommand;
import org.jobsite.employer.application.query.CompanyProfileDto;
import org.jobsite.employer.application.query.GetCompanyProfileQuery;
import org.jobsite.employer.application.query.GetMyEmployerQuery;
import org.jobsite.employer.application.query.MyEmployerDto;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.events.EmployerProfileUpdated;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.RegistrationStep;
import org.jobsite.employer.domain.model.UserText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S3 — Step 2, profile update, public profile (package §10, AC-02, AC-04, AC-18, AC-32). */
@Tag("BC-05")
class CompanyProfileAcceptanceTest {

  private static final Address ADDRESS = new Address("Ramallah", "Al-Bireh", "Main Street 1");
  private static final UserText DESCRIPTION =
      new UserText("We build trading software.", Language.EN);

  private final EmployerHarness h = new EmployerHarness();

  private Result<Void> step2(EmployerId id, Actor actor, String industry, String size) {
    return h.bus.send(
        new CompleteRegistrationStep2Command(
            id, url("https://acme.test"), industry, size, ADDRESS, DESCRIPTION, actor));
  }

  private Result<Void> update(Registered r, String name, String industry, Actor actor) {
    return h.bus.send(
        new UpdateCompanyProfileCommand(
            r.employerId(),
            name,
            DESCRIPTION,
            industry,
            SIZE,
            ADDRESS,
            url("https://acme.test"),
            actor));
  }

  @Test
  @DisplayName(
      "AC-BC05-04 AC-BC05-02 Q-BC05-P15 Step 2 before activation (PENDING_ACTIVATION) by the OWNER: STEP_2_DONE and #21c with the changed fields")
  void step2BeforeActivation() {
    Registered r = h.givenRegistered("C-1001");

    assertSuccess(step2(r.employerId(), r.ownerActor(), INDUSTRY, SIZE));

    assertThat(h.employer(r.employerId()).registrationStep())
        .isEqualTo(RegistrationStep.STEP_2_DONE);
    List<EmployerProfileUpdated> updates = h.events(EmployerProfileUpdated.class, r.employerId());
    assertThat(updates).hasSize(1);
    assertThat(updates.get(0).changedFields()).isNotEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-04 AC-BC05-02 Step 2 after activation stores website, industry, size, address and description (read back through the public profile reader)")
  void step2AfterActivation() {
    Registered r = h.givenActive("C-1002");

    assertSuccess(step2(r.employerId(), r.ownerActor(), INDUSTRY, SIZE));

    EmployerPublicProfile p = h.publicProfileReader.findPublicProfile(r.employerId()).orElseThrow();
    assertThat(p.website()).isEqualTo("https://acme.test");
    assertThat(p.industryCode()).isEqualTo(INDUSTRY);
    assertThat(p.companySizeCode()).isEqualTo(SIZE);
    assertThat(p.governorate()).isEqualTo("Ramallah");
    assertThat(p.locality()).isEqualTo("Al-Bireh");
    assertThat(p.description()).isEqualTo(DESCRIPTION.text());
    assertThat(p.descriptionLanguage()).isEqualToIgnoringCase("en");
    assertThat(h.events(EmployerProfileUpdated.class, r.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "package §10 Step 2 errors: unknown industry / company size -> EMPLOYER_UNKNOWN_INDUSTRY / _UNKNOWN_COMPANY_SIZE, relative website -> _INVALID_URL, unknown employer -> _NOT_FOUND, RECRUITER -> _NOT_OWNER; no event")
  void step2Errors() {
    Registered r = h.givenActive("C-1003");
    UserAccountId recruiter = h.givenMember(r, MembershipRole.RECRUITER);
    h.events.clear();

    assertFailure(step2(r.employerId(), r.ownerActor(), "NOPE", SIZE), Codes.UNKNOWN_INDUSTRY);
    assertFailure(
        step2(r.employerId(), r.ownerActor(), INDUSTRY, "NOPE"), Codes.UNKNOWN_COMPANY_SIZE);
    assertFailure(
        h.bus.send(
            new CompleteRegistrationStep2Command(
                r.employerId(), url("acme"), INDUSTRY, SIZE, ADDRESS, DESCRIPTION, r.ownerActor())),
        Codes.INVALID_URL);
    assertFailure(
        step2(new EmployerId(UUID.randomUUID()), r.ownerActor(), INDUSTRY, SIZE), Codes.NOT_FOUND);
    assertFailure(
        step2(r.employerId(), TestActors.employerRecruiter(recruiter), INDUSTRY, SIZE),
        Codes.NOT_OWNER,
        ErrorKind.FORBIDDEN);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A14 TaxonomyReader says industry X is unknown in INDUSTRY -> UpdateCompanyProfile EMPLOYER_UNKNOWN_INDUSTRY, no event")
  void updateUnknownIndustry() {
    Registered r = h.givenActive("C-2001");
    h.events.clear();

    assertFailure(update(r, "Acme", "X", r.ownerActor()), Codes.UNKNOWN_INDUSTRY);

    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-20 UpdateCompanyProfile changes are visible at once and publish #21c with changedFields; an unchanged repeat publishes nothing; a blank name -> EMPLOYER_FIELD_INVALID")
  void updateProfile() {
    Registered r = h.givenActive("C-2002");
    assertSuccess(step2(r.employerId(), r.ownerActor(), INDUSTRY, SIZE));
    h.events.clear();

    assertSuccess(update(r, "Acme Trading Ltd", OTHER_INDUSTRY, r.ownerActor()));

    EmployerPublicProfile p = h.publicProfileReader.findPublicProfile(r.employerId()).orElseThrow();
    assertThat(p.name()).isEqualTo("Acme Trading Ltd");
    assertThat(p.industryCode()).isEqualTo(OTHER_INDUSTRY);
    List<EmployerProfileUpdated> updates = h.events(EmployerProfileUpdated.class, r.employerId());
    assertThat(updates).hasSize(1);
    assertThat(updates.get(0).changedFields()).isNotEmpty();

    assertSuccess(update(r, "Acme Trading Ltd", OTHER_INDUSTRY, r.ownerActor()));
    assertThat(h.events(EmployerProfileUpdated.class, r.employerId())).hasSize(1);

    assertFailure(update(r, "  ", OTHER_INDUSTRY, r.ownerActor()), Codes.FIELD_INVALID);
  }

  @Test
  @DisplayName(
      "T-BC05-A28 AC-BC05-32 a RECRUITER of E: UpdateCompanyProfile -> EMPLOYER_NOT_OWNER; GetMyEmployer succeeds without document metadata (the OWNER sees it)")
  void recruiterReadsButCannotChange() {
    Registered r = h.givenActive("C-3001");
    UserAccountId recruiter = h.givenMember(r, MembershipRole.RECRUITER);
    DocumentId doc = h.givenDocument(r, "Registration certificate");
    Actor recruiterActor = TestActors.employerRecruiter(recruiter);

    assertFailure(
        update(r, "Hacked", INDUSTRY, recruiterActor), Codes.NOT_OWNER, ErrorKind.FORBIDDEN);

    MyEmployerDto asRecruiter = assertSuccess(h.bus.ask(new GetMyEmployerQuery(recruiterActor)));
    assertThat(asRecruiter.employerId()).isEqualTo(r.employerId());
    assertThat(asRecruiter.status()).isEqualTo("ACTIVE");
    assertThat(asRecruiter.documents()).isNullOrEmpty();

    MyEmployerDto asOwner = assertSuccess(h.bus.ask(new GetMyEmployerQuery(r.ownerActor())));
    assertThat(asOwner.documents()).extracting(d -> d.documentId()).containsExactly(doc);
    assertThat(asOwner.members()).hasSize(2);
    assertThat(asOwner.registrationStep()).isEqualTo("STEP_1_DONE");
    assertThat(asOwner.verificationStatus()).isEqualTo("PENDING");
    assertThat(asOwner.verifiedBadge()).isFalse();
  }

  @Test
  @DisplayName(
      "package §10 GetMyEmployer for a user without membership -> EMPLOYER_NOT_MEMBER (NOT_FOUND)")
  void getMyEmployerNotMember() {
    assertFailure(
        h.bus.ask(new GetMyEmployerQuery(TestActors.employerOwner(h.newUser()))),
        Codes.NOT_MEMBER,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC05-A36 AC-BC05-18 GetCompanyProfile returns name, logo URL, image URLs (DocumentStore.publicUrl), description, industry, size and location")
  void profileReadWithUrls() {
    Registered r = h.givenActive("C-4001");
    assertSuccess(step2(r.employerId(), r.ownerActor(), INDUSTRY, SIZE));
    DocumentId logo =
        assertSuccess(
            h.bus.send(
                new SetLogoCommand(
                    r.employerId(), "logo.png", "image/png", MB, bytes(8), r.ownerActor())));
    DocumentId image1 =
        assertSuccess(
            h.bus.send(
                new AddCompanyImageCommand(
                    r.employerId(), "a.png", "image/png", MB, bytes(8), r.ownerActor())));
    DocumentId image2 =
        assertSuccess(
            h.bus.send(
                new AddCompanyImageCommand(
                    r.employerId(), "b.jpg", "image/jpeg", MB, bytes(8), r.ownerActor())));

    CompanyProfileDto dto = assertSuccess(h.bus.ask(new GetCompanyProfileQuery(r.employerId())));

    EmployerPublicProfile p = dto.profile();
    assertThat(p.employerId()).isEqualTo(r.employerId());
    assertThat(p.name()).isEqualTo(EmployerHarness.COMPANY_NAME);
    assertThat(p.description()).isEqualTo(DESCRIPTION.text());
    assertThat(p.industryCode()).isEqualTo(INDUSTRY);
    assertThat(p.companySizeCode()).isEqualTo(SIZE);
    assertThat(p.governorate()).isEqualTo("Ramallah");
    assertThat(p.locality()).isEqualTo("Al-Bireh");
    assertThat(p.logoDocumentId()).isEqualTo(logo);
    assertThat(p.imageDocumentIds()).containsExactly(image1, image2);
    assertThat(p.status()).isEqualTo("ACTIVE");
    assertThat(p.verifiedBadge()).isFalse();
    assertThat(dto.logoUrl()).isEqualTo(publicUrlOf(logo));
    assertThat(dto.imageUrls()).containsExactly(publicUrlOf(image1), publicUrlOf(image2));
  }

  @Test
  @DisplayName(
      "package §10 GetCompanyProfile -> EMPLOYER_NOT_FOUND for an unknown or a not ACTIVE employer, while EmployerPublicProfileReader returns any status (no contact data)")
  void profileNotFoundUnlessActive() {
    Registered pending = h.givenRegistered("C-5001");

    assertFailure(
        h.bus.ask(new GetCompanyProfileQuery(pending.employerId())),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.ask(new GetCompanyProfileQuery(new EmployerId(UUID.randomUUID()))), Codes.NOT_FOUND);
    assertThat(h.publicProfileReader.findPublicProfile(pending.employerId()).orElseThrow().status())
        .isEqualTo("PENDING_ACTIVATION");
    assertThat(h.publicProfileReader.findPublicProfile(new EmployerId(UUID.randomUUID())))
        .isEmpty();
  }
}
