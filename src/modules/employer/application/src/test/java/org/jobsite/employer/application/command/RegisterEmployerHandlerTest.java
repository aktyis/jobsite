package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.junit.jupiter.api.Test;

/** Package §10 "zeroed after use": the password char[] is wiped on every path (audit T3). */
class RegisterEmployerHandlerTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Iam iam = new Fixtures.Iam();
  private final RegisterEmployerHandler handler =
      new RegisterEmployerHandler(
          employers,
          iam,
          new RecordingEventPublisher(),
          new MutableClock(Fixtures.T0),
          new SequentialIdGenerator());

  private static RegisterEmployerCommand command(String companyId, char[] password) {
    return new RegisterEmployerCommand(
        "Acme", "o@acme.test", "+970599000001", companyId, null, null, password, Language.EN);
  }

  private static void assertWiped(char[] password) {
    for (char ch : password) {
      assertThat(ch).isEqualTo('\0');
    }
  }

  @Test
  void thePasswordIsWipedAfterASuccessfulRegistration() {
    char[] password = "Secret-1234".toCharArray();

    Result<EmployerId> r = handler.handle(command("C-P1", password));

    assertThat(r.isSuccess()).isTrue();
    assertThat(iam.passwordSeen).isSameAs(password);
    assertWiped(password);
  }

  @Test
  void thePasswordIsWipedAfterARefusedRegistration() {
    employers.put(Fixtures.activeEmployer(new UserAccountId(UUID.randomUUID()), "C-P2"));
    char[] password = "Secret-1234".toCharArray();

    Result<EmployerId> r = handler.handle(command("C-P2", password));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_COMPANY_ID_TAKEN");
    assertThat(iam.calls).isEmpty();
    assertWiped(password);
  }

  @Test
  void aMissingPasswordDoesNotThrow() {
    assertThat(handler.handle(command("C-P3", null)).isSuccess()).isTrue();
  }
}
