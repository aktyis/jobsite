package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.junit.jupiter.api.Test;

/** Review S7: over-long input is a 400 EMPLOYER_FIELD_INVALID before any port is called. */
class FieldLengthTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Iam iam = new Fixtures.Iam();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final UserAccountId owner = new UserAccountId(UUID.randomUUID());
  private final EmployerId unknown = new EmployerId(UUID.randomUUID());
  private final TaxonomyReader taxonomy =
      (list, code) -> {
        throw new AssertionError("taxonomy must not be asked");
      };

  private static void assertFieldInvalid(Result<?> r, String field) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("EMPLOYER_FIELD_INVALID");
    assertThat(r.error().message()).contains("'" + field + "'");
  }

  @Test
  void registrationWithAnOverLongCompanyNameProvisionsNothing() {
    Result<EmployerId> r =
        new RegisterEmployerHandler(employers, iam, events, clock, new SequentialIdGenerator())
            .handle(
                new RegisterEmployerCommand(
                    "x".repeat(201),
                    "o@acme.test",
                    "+970599000001",
                    "C-L1",
                    null,
                    null,
                    "Secret-1234".toCharArray(),
                    Language.EN));

    assertFieldInvalid(r, "companyName");
    assertThat(iam.calls).isEmpty();
    assertThat(employers.byId).isEmpty();
  }

  @Test
  void profileUpdateChecksLengthsBeforeLoadingTheEmployer() {
    assertFieldInvalid(
        new UpdateCompanyProfileHandler(employers, taxonomy, events, clock)
            .handle(
                new UpdateCompanyProfileCommand(
                    unknown,
                    "Acme",
                    null,
                    "IT",
                    "S",
                    new Address("Gaza", "x".repeat(101), null),
                    null,
                    TestActors.employerOwner(owner))),
        "locality");
  }

  @Test
  void step2ChecksLengthsBeforeLoadingTheEmployer() {
    assertFieldInvalid(
        new CompleteRegistrationStep2Handler(employers, taxonomy, events, clock)
            .handle(
                new CompleteRegistrationStep2Command(
                    unknown,
                    null,
                    "x".repeat(101),
                    "S",
                    null,
                    null,
                    TestActors.employerOwner(owner))),
        "industry");
  }

  @Test
  void documentUploadWithAnOverLongDisplayNameStoresNothing() {
    CompensationTest.Store store = new CompensationTest.Store();

    assertFieldInvalid(
        new UploadCompanyDocumentHandler(employers, store, events, clock)
            .handle(
                new UploadCompanyDocumentCommand(
                    unknown,
                    CompanyDocumentType.OTHER,
                    "x".repeat(201),
                    "application/pdf",
                    10,
                    new ByteArrayInputStream(new byte[10]),
                    TestActors.employerOwner(owner))),
        "displayName");
    assertThat(store.stored).isEmpty();
  }
}
