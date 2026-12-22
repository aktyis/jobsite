package org.jobsite.employer.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.employer.application.command.ClaimAutoCheckBatchCommand;
import org.jobsite.employer.application.command.ClaimedAutoCheck;
import org.jobsite.employer.application.command.RecordAutoCheckResultCommand;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.port.GovernmentRegistry;
import org.jobsite.employer.domain.service.AutomaticVerificationService;
import org.junit.jupiter.api.Test;

/** SAGA-EV-2 and review S2: claim → check → record → sync; an expired lease is not checked. */
class VerificationAutoCheckWorkerTest {

  private final MutableClock clock =
      new MutableClock(java.time.Instant.parse("2026-12-08T09:00:00Z"));
  private final List<Object> sent = new ArrayList<>();
  private final List<String> registryCalls = new ArrayList<>();
  private final List<ClaimedAutoCheck> batch = new ArrayList<>();

  private final GovernmentRegistry registry =
      new GovernmentRegistry() {
        @Override
        public CheckOutcome checkRegistrationNumber(RegistrationNumber n) {
          registryCalls.add("reg");
          clock.advance(Duration.ofSeconds(70));
          return CheckOutcome.MATCH;
        }

        @Override
        public CheckOutcome checkVatNumber(VatNumber n) {
          registryCalls.add("vat");
          return CheckOutcome.MATCH;
        }

        @Override
        public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
          registryCalls.add("mobile");
          return CheckOutcome.MATCH;
        }
      };

  private final CommandBus commands =
      new CommandBus() {
        @Override
        public <R> Result<R> send(Command<R> command) {
          throw new AssertionError("the worker sends under a system context");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> send(Command<R> command, MessageContext context) {
          sent.add(command);
          if (command instanceof ClaimAutoCheckBatchCommand) {
            return (Result<R>) Result.success(List.copyOf(batch));
          }
          if (command instanceof RecordAutoCheckResultCommand) {
            return (Result<R>) Result.success(VerificationState.VERIFIED);
          }
          return (Result<R>) Result.success();
        }
      };

  private ClaimedAutoCheck claimed(String companyId) {
    return new ClaimedAutoCheck(
        new VerificationRequestId(UUID.randomUUID()),
        new EmployerId(UUID.randomUUID()),
        new CompanyIdentity(
            CompanyId.of(companyId).value(),
            RegistrationNumber.of("R" + companyId).value(),
            VatNumber.of("V" + companyId).value()),
        MobileNumber.of("+970599000001").value(),
        clock.instant().plusSeconds(60));
  }

  private VerificationAutoCheckWorker worker() {
    return new VerificationAutoCheckWorker(
        commands,
        new AutomaticVerificationService(registry, Runnable::run, Duration.ofSeconds(3), clock),
        new SequentialIdGenerator(),
        clock);
  }

  @Test
  void claimThenRecordThenSyncPerRequest() {
    ClaimedAutoCheck c = claimed("C-W1");
    batch.add(c);

    assertThat(worker().runOnce()).isOne();

    assertThat(sent).hasSize(3);
    assertThat(sent.get(1)).isInstanceOf(RecordAutoCheckResultCommand.class);
    assertThat(sent.get(2)).isEqualTo(new SyncEmployerVerificationStatusCommand(c.employerId()));
  }

  @Test
  void aRequestWhoseLeaseExpiredDuringTheBatchIsNotChecked() {
    batch.add(claimed("C-W2"));
    batch.add(claimed("C-W3"));

    assertThat(worker().runOnce())
        .as("the first check takes 70 s, beyond the 60 s lease of the second")
        .isOne();

    assertThat(registryCalls.stream().filter("reg"::equals)).hasSize(1);
    assertThat(sent.stream().filter(RecordAutoCheckResultCommand.class::isInstance)).hasSize(1);
  }
}
