package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.AddCompanyImageCommand;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.CompleteRegistrationStep2Command;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.application.command.SetLogoCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.application.query.ListCompanyDocumentsQuery;
import org.jobsite.employer.contracts.api.CompanyDocumentView;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerMembership;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.RegistrationStep;
import org.jobsite.employer.domain.model.UserText;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.jobsite.employer.integration.support.FakeUpstreamTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Slices S1, S5, S6 — persistence round trip and the unique guards under concurrency. */
class EmployerPersistenceIT extends EmployerIntegrationTest {

  private static final long MB = 1024L * 1024L;

  @Autowired EmployerRepository employers;
  @Autowired EmployerPublicProfileReader publicProfileReader;

  private static ByteArrayInputStream content() {
    return new ByteArrayInputStream(new byte[32]);
  }

  private static <T> List<T> concurrently(List<Callable<T>> calls) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(calls.size());
    try {
      List<Future<T>> futures = new ArrayList<>();
      for (Callable<T> c : calls) {
        futures.add(pool.submit(c));
      }
      List<T> results = new ArrayList<>();
      for (Future<T> f : futures) {
        results.add(f.get(60, TimeUnit.SECONDS));
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  @DisplayName(
      "T-BC05-I02 save/load an Employer with members, logo, images and documents: the reloaded aggregate and the read models equal what was written")
  void roundTrip() {
    Registered r = registerActive(newCompanyId());
    assertSuccess(
        commands.send(
            new CompleteRegistrationStep2Command(
                r.employerId(),
                URI.create("https://acme.test"),
                FakeUpstreamTaxonomyReader.INDUSTRY,
                FakeUpstreamTaxonomyReader.SIZE,
                new Address("Nablus", "Old City", "Street 2"),
                new UserText("نبذة عن الشركة", Language.AR),
                r.ownerActor())));
    DocumentId logo =
        assertSuccess(
            commands.send(
                new SetLogoCommand(
                    r.employerId(), "logo.png", "image/png", MB, content(), r.ownerActor())));
    DocumentId img1 =
        assertSuccess(
            commands.send(
                new AddCompanyImageCommand(
                    r.employerId(), "a.png", "image/png", MB, content(), r.ownerActor())));
    DocumentId img2 =
        assertSuccess(
            commands.send(
                new AddCompanyImageCommand(
                    r.employerId(), "b.jpg", "image/jpeg", MB, content(), r.ownerActor())));
    DocumentId doc =
        assertSuccess(
            commands.send(
                new UploadCompanyDocumentCommand(
                    r.employerId(),
                    CompanyDocumentType.VAT_CERTIFICATE,
                    "VAT certificate",
                    "application/pdf",
                    MB,
                    content(),
                    r.ownerActor())));
    UserAccountId recruiter = new UserAccountId(UUID.randomUUID());
    assertSuccess(
        commands.send(
            new AddMemberCommand(
                r.employerId(), recruiter, MembershipRole.RECRUITER, r.ownerActor())));

    Employer e = employers.findById(r.employerId()).orElseThrow();

    assertThat(e.status()).isEqualTo(EmployerStatus.ACTIVE);
    assertThat(e.registrationStep()).isEqualTo(RegistrationStep.STEP_2_DONE);
    assertThat(e.companyIdentity().companyId().value()).isEqualTo(r.companyId());
    assertThat(e.companyIdentity().registrationNumber().value()).isEqualTo("R" + r.companyId());
    assertThat(e.companyIdentity().vatNumber().value()).isEqualTo("V" + r.companyId());
    assertThat(e.members())
        .extracting(EmployerMembership::userAccountId, EmployerMembership::role)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(r.owner(), MembershipRole.OWNER),
            org.assertj.core.groups.Tuple.tuple(recruiter, MembershipRole.RECRUITER));
    assertThat(employers.findByMemberUserAccountId(recruiter).orElseThrow().id())
        .isEqualTo(r.employerId());

    EmployerPublicProfile p = publicProfileReader.findPublicProfile(r.employerId()).orElseThrow();
    assertThat(p.logoDocumentId()).isEqualTo(logo);
    assertThat(p.imageDocumentIds()).containsExactly(img1, img2);
    assertThat(p.description()).isEqualTo("نبذة عن الشركة");
    assertThat(p.descriptionLanguage()).isEqualToIgnoringCase("ar");
    assertThat(p.governorate()).isEqualTo("Nablus");
    assertThat(p.locality()).isEqualTo("Old City");
    assertThat(p.website()).isEqualTo("https://acme.test");
    List<CompanyDocumentView> docs =
        assertSuccess(queries.ask(new ListCompanyDocumentsQuery(r.employerId(), r.ownerActor())));
    assertThat(docs)
        .singleElement()
        .satisfies(d -> {
          assertThat(d.documentId()).isEqualTo(doc);
          assertThat(d.type()).isEqualTo("VAT_CERTIFICATE");
          assertThat(d.displayName()).isEqualTo("VAT certificate");
          assertThat(d.uploadedAt()).isNotNull();
        });
    assertThat(
            count(
                "SELECT count(*) FROM employer.membership_change WHERE employer_id = ?"
                    + " AND user_account_id = ? AND change = 'ADDED' AND role = 'RECRUITER'",
                r.employerId().value(),
                recruiter.value()))
        .as("T-BC05-A22 membership_change ADDED")
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC05-I03 AC-BC05-03 two registrations with the same company_id at the same time: one succeeds, the other fails on uq_employer_company_id -> EMPLOYER_COMPANY_ID_TAKEN and its IAM account is deleted again (compensation)")
  void concurrentSameCompanyId() throws Exception {
    String companyId = newCompanyId();
    iam.holdCreates(2);
    RegisterEmployerCommand a = registration(companyId);
    RegisterEmployerCommand b =
        new RegisterEmployerCommand(
            "Other " + companyId,
            "other-" + companyId.toLowerCase(Locale.ROOT) + "@acme.test",
            newMobile(),
            companyId,
            null,
            null,
            PASSWORD.toCharArray(),
            Language.AR);

    List<Result<EmployerId>> results =
        concurrently(
            List.<Callable<Result<EmployerId>>>of(() -> commands.send(a), () -> commands.send(b)));

    assertThat(results).filteredOn(Result::isSuccess).hasSize(1);
    Result<EmployerId> loser = results.stream().filter(Result::isFailure).findFirst().orElseThrow();
    assertThat(loser.error().code()).isEqualTo("EMPLOYER_COMPANY_ID_TAKEN");
    assertThat(iam.calls("delete")).hasSize(1);
    assertThat(count("SELECT count(*) FROM employer.employer WHERE company_id = ?", companyId))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM employer.outbox WHERE event_type = 'EmployerRegistered'"
                    + " AND aggregate_id = ?",
                results.stream()
                    .filter(Result::isSuccess)
                    .findFirst()
                    .orElseThrow()
                    .value()
                    .value()
                    .toString()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC05-I07 T-BC05-A23 AC-BC05-24 the same user added to two employers at the same time: the employer_membership PK lets one win, the other gets EMPLOYER_USER_ALREADY_MEMBER, its IAM grant is revoked again and no membership row remains for it")
  void concurrentMembership() throws Exception {
    Registered e1 = registerActive(newCompanyId());
    Registered e2 = registerActive(newCompanyId());
    UserAccountId u = new UserAccountId(UUID.randomUUID());
    iam.holdGrants(2);

    List<Result<Void>> results =
        concurrently(
            List.<Callable<Result<Void>>>of(
                () ->
                    commands.send(
                        new AddMemberCommand(
                            e1.employerId(), u, MembershipRole.RECRUITER, e1.ownerActor())),
                () ->
                    commands.send(
                        new AddMemberCommand(
                            e2.employerId(), u, MembershipRole.RECRUITER, e2.ownerActor()))));

    assertThat(results).filteredOn(Result::isSuccess).hasSize(1);
    assertThat(results.stream().filter(Result::isFailure).findFirst().orElseThrow().error().code())
        .isEqualTo("EMPLOYER_USER_ALREADY_MEMBER");
    assertThat(iam.calls("grant")).hasSize(2);
    assertThat(iam.calls("revoke")).containsExactly("revoke:" + u.value() + ":EMPLOYER_RECRUITER");
    assertThat(
            count(
                "SELECT count(*) FROM employer.employer_membership WHERE user_account_id = ?",
                u.value()))
        .isOne();
    EmployerId winner = results.get(0).isSuccess() ? e1.employerId() : e2.employerId();
    assertThat(membershipReader.findByUserAccountId(u).orElseThrow().employerId())
        .isEqualTo(winner);
  }
}
