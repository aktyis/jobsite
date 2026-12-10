package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.bytes;
import static org.jobsite.employer.acceptance.support.EmployerHarness.url;
import static org.jobsite.employer.acceptance.support.FakeTaxonomyReader.INDUSTRY;
import static org.jobsite.employer.acceptance.support.FakeTaxonomyReader.SIZE;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.command.AddCompanyImageCommand;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.CompleteRegistrationStep2Command;
import org.jobsite.employer.application.command.DeleteCompanyDocumentCommand;
import org.jobsite.employer.application.command.RemoveCompanyImageCommand;
import org.jobsite.employer.application.command.RemoveMemberCommand;
import org.jobsite.employer.application.command.ReplaceCompanyDocumentCommand;
import org.jobsite.employer.application.command.SetLogoCommand;
import org.jobsite.employer.application.command.UpdateCompanyProfileCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.application.query.ListCompanyDocumentsQuery;
import org.jobsite.employer.contracts.api.CompanyDocumentView;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.UserText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * INV-04, INV-12, package §10 ("OWNER checks use {@code actor.userAccountId()} + the membership of
 * the target employer"): the ACTIVE OWNER of employer B is refused on every manage command of
 * employer A with {@code EMPLOYER_NOT_OWNER} (FORBIDDEN), and nothing happens: no document stored
 * or deleted, no IAM call, no event, A unchanged. A role-only check ({@code EMPLOYER_OWNER} in
 * {@code actor.roles()}) fails this class (test audit B-1).
 *
 * <p>Fixture: A is REVOKED with no open request (so RequestReverification would be allowed for A's
 * own OWNER), has a logo, one image, one document and a RECRUITER, so the only reason left to
 * refuse each command is the actor.
 */
@Tag("BC-05")
class CrossTenantAuthorizationAcceptanceTest {

  private static final Address ADDRESS = new Address("Jenin", "Center", "Line 1");
  private static final UserText TEXT = new UserText("Changed by someone else", Language.EN);

  private final EmployerHarness h = new EmployerHarness();

  /** The tenant fixture shared by every case. */
  private record Fixture(
      Registered a,
      Actor otherOwner,
      DocumentId image,
      DocumentId document,
      UserAccountId recruiter) {}

  enum Write {
    COMPLETE_STEP_2 {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new CompleteRegistrationStep2Command(
                f.a().employerId(),
                url("https://evil.test"),
                INDUSTRY,
                SIZE,
                ADDRESS,
                TEXT,
                f.otherOwner()));
      }
    },
    UPDATE_PROFILE {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new UpdateCompanyProfileCommand(
                f.a().employerId(),
                "Hijacked",
                TEXT,
                INDUSTRY,
                SIZE,
                ADDRESS,
                url("https://evil.test"),
                f.otherOwner()));
      }
    },
    SET_LOGO {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new SetLogoCommand(
                f.a().employerId(), "x.png", "image/png", 64, bytes(64), f.otherOwner()));
      }
    },
    ADD_IMAGE {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new AddCompanyImageCommand(
                f.a().employerId(), "x.png", "image/png", 64, bytes(64), f.otherOwner()));
      }
    },
    REMOVE_IMAGE {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new RemoveCompanyImageCommand(f.a().employerId(), f.image(), f.otherOwner()));
      }
    },
    UPLOAD_DOCUMENT {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new UploadCompanyDocumentCommand(
                f.a().employerId(),
                CompanyDocumentType.VAT_CERTIFICATE,
                "Forged",
                "application/pdf",
                64,
                bytes(64),
                f.otherOwner()));
      }
    },
    REPLACE_DOCUMENT {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new ReplaceCompanyDocumentCommand(
                f.a().employerId(),
                f.document(),
                "forged.pdf",
                "application/pdf",
                64,
                bytes(64),
                f.otherOwner()));
      }
    },
    DELETE_DOCUMENT {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new DeleteCompanyDocumentCommand(f.a().employerId(), f.document(), f.otherOwner()));
      }
    },
    ADD_MEMBER {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new AddMemberCommand(
                f.a().employerId(), h.newUser(), MembershipRole.OWNER, f.otherOwner()));
      }
    },
    REMOVE_MEMBER {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.bus.send(
            new RemoveMemberCommand(f.a().employerId(), f.recruiter(), f.otherOwner()));
      }
    },
    REQUEST_REVERIFICATION {
      @Override
      Result<?> send(EmployerHarness h, Fixture f) {
        return h.verificationProcess.requestReverification(f.a().employerId(), f.otherOwner());
      }
    };

    abstract Result<?> send(EmployerHarness h, Fixture f);
  }

  private Fixture givenTwoTenants() {
    Registered a = h.givenVerified("C-T001");
    assertSuccess(
        h.adminCommands.revokeVerification(a.employerId(), EmployerHarness.OFFICER, "fraud"));
    assertSuccess(
        h.bus.send(
            new SetLogoCommand(
                a.employerId(), "logo.png", "image/png", 64, bytes(64), a.ownerActor())));
    DocumentId image =
        assertSuccess(
            h.bus.send(
                new AddCompanyImageCommand(
                    a.employerId(), "a.png", "image/png", 64, bytes(64), a.ownerActor())));
    DocumentId document = h.givenDocument(a, "Registration certificate");
    UserAccountId recruiter = h.givenMember(a, MembershipRole.RECRUITER);
    Registered b = h.givenActive("C-T002");
    return new Fixture(a, b.ownerActor(), image, document, recruiter);
  }

  private record Snapshot(
      EmployerPublicProfile profile,
      List<UserAccountId> members,
      List<CompanyDocumentView> documents,
      int requests,
      String verificationStatus,
      List<IntegrationEvent> events,
      int stored,
      int deleted,
      List<String> iamCalls) {}

  private Snapshot snapshot(Fixture f) {
    return new Snapshot(
        h.publicProfileReader.findPublicProfile(f.a().employerId()).orElseThrow(),
        h.membershipReader.memberUserAccountIds(f.a().employerId()),
        assertSuccess(
            h.bus.ask(new ListCompanyDocumentsQuery(f.a().employerId(), f.a().ownerActor()))),
        h.requests(f.a().employerId()).size(),
        String.valueOf(h.employer(f.a().employerId()).verificationStatus()),
        h.events.events(),
        h.documents.stored().size(),
        h.documents.deleted().size(),
        h.iam.calls());
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(Write.class)
  @DisplayName(
      "B-1 INV-04 INV-12 AC-BC05-32 the OWNER of employer B on a manage command of employer A -> EMPLOYER_NOT_OWNER (FORBIDDEN); nothing stored or deleted, no IAM call, no event, A unchanged")
  void ownerOfAnotherEmployerIsRefused(Write write) {
    Fixture f = givenTwoTenants();
    Snapshot before = snapshot(f);

    Result<?> r = write.send(h, f);

    assertFailure(r, Codes.NOT_OWNER, ErrorKind.FORBIDDEN);
    assertThat(snapshot(f)).isEqualTo(before);
  }
}
