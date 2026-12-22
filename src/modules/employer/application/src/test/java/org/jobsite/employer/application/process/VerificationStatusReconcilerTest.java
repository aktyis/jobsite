package org.jobsite.employer.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.junit.jupiter.api.Test;

/** SAGA-EV-4 / Q-BC05-P17: per-employer failure count, exactly one WARN at the third failure. */
class VerificationStatusReconcilerTest {

  private final EmployerId failing = new EmployerId(UUID.randomUUID());
  private final EmployerId healthy = new EmployerId(UUID.randomUUID());
  private final List<EmployerId> synced = new ArrayList<>();
  private final Set<EmployerId> broken = new java.util.HashSet<>(Set.of(failing));
  private boolean throwInstead;
  private boolean failingIsCandidate = true;
  private final RecordingLogger log = new RecordingLogger();

  private final CommandBus commands =
      new CommandBus() {
        @Override
        public <R> Result<R> send(Command<R> command) {
          throw new AssertionError("must send under a system context");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> send(Command<R> command, MessageContext context) {
          EmployerId id = ((SyncEmployerVerificationStatusCommand) command).employerId();
          if (broken.contains(id)) {
            if (throwInstead) {
              throw new IllegalStateException("store unreachable");
            }
            return Result.failure(Error.unavailable("EMPLOYER_STORE_DOWN", "down"));
          }
          synced.add(id);
          return (Result<R>) Result.success();
        }
      };

  private final QueryBus queries =
      new QueryBus() {
        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> ask(Query<R> query) {
          return (Result<R>)
              Result.success(failingIsCandidate ? List.of(failing, healthy) : List.of(healthy));
        }
      };

  private final VerificationStatusReconciler reconciler =
      new VerificationStatusReconciler(commands, queries, new SequentialIdGenerator(), log);

  @Test
  void warnsExactlyOnceAtTheThirdConsecutiveFailure() {
    reconciler.run();
    reconciler.run();
    assertThat(log.warnings()).isEmpty();
    assertThat(log.infos()).hasSize(2);

    reconciler.run();
    assertThat(log.warnings()).singleElement().asString().contains(failing.value().toString());

    reconciler.run();
    assertThat(log.warnings()).as("no WARN loop").hasSize(1);
    assertThat(synced).containsOnly(healthy).hasSize(4);
  }

  @Test
  void exceptionsCountAsFailuresAndSuccessResetsTheCount() {
    throwInstead = true;
    reconciler.run();
    reconciler.run();
    broken.clear();
    reconciler.run();
    broken.add(failing);
    reconciler.run();
    reconciler.run();

    assertThat(log.warnings()).as("count was reset by the success").isEmpty();

    reconciler.run();
    assertThat(log.warnings()).hasSize(1);
  }

  @Test
  void anEmployerNoLongerACandidateIsForgotten() {
    reconciler.run();
    reconciler.run();
    assertThat(reconciler.failureCount(failing)).isEqualTo(2);

    failingIsCandidate = false;
    reconciler.run();
    assertThat(reconciler.failureCount(failing)).isZero();

    failingIsCandidate = true;
    reconciler.run();
    reconciler.run();
    assertThat(log.warnings()).as("the count restarted").isEmpty();
  }

  /** A System.Logger that keeps formatted messages per level. */
  static final class RecordingLogger implements System.Logger {
    final List<String> lines = new ArrayList<>();

    List<String> warnings() {
      return lines.stream().filter(l -> l.startsWith("WARNING ")).toList();
    }

    List<String> infos() {
      return lines.stream().filter(l -> l.startsWith("INFO ")).toList();
    }

    @Override
    public String getName() {
      return "test";
    }

    @Override
    public boolean isLoggable(Level level) {
      return true;
    }

    @Override
    public void log(Level level, ResourceBundle bundle, String msg, Throwable thrown) {
      lines.add(level.name() + " " + msg);
    }

    @Override
    public void log(Level level, ResourceBundle bundle, String format, Object... params) {
      lines.add(
          level.name()
              + " "
              + (params == null ? format : java.text.MessageFormat.format(format, params)));
    }

    @Override
    public void log(Level level, Supplier<String> msgSupplier) {
      lines.add(level.name() + " " + msgSupplier.get());
    }
  }
}
