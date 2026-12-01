package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA_REJECTED_CODE;

import java.util.UUID;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.kernel.integration.support.FixtureFailure;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaAsksBeta;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCallsAlpha;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCallsBeta;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaContextProbe;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaCreateItem;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.Mode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Foundations §5.5 K-47: nested cross-module send (REQUIRES_NEW) and ask (read-only join). */
class NestedCallsIT extends KernelIntegrationTest {

  @Test
  @DisplayName(
      "T-KRN-149 K-47 a nested cross-module send commits on its own and returns B's Result to A")
  void nestedSendCommits() {
    UUID alpha = UUID.randomUUID();
    UUID beta = UUID.randomUUID();

    Result<String> result =
        commandBus.send(new AlphaCallsBeta(alpha, beta, Mode.SUCCEED, Mode.SUCCEED));

    assertThat(result).isEqualTo(Result.success("beta-success"));
    assertThat(probe.result("nested:" + alpha)).contains(Result.success(beta));
    assertThat(itemExists("kernel_alpha", alpha)).isTrue();
    assertThat(itemExists("kernel_beta", beta)).isTrue();
    assertThat(outbox("kernel_beta", beta.toString(), "BetaItemCreated")).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-KRN-150 K-47 a later Failure of A does not undo B's committed change and outbox rows")
  void outerFailureKeepsInner() {
    UUID alpha = UUID.randomUUID();
    UUID beta = UUID.randomUUID();

    Result<String> result =
        commandBus.send(new AlphaCallsBeta(alpha, beta, Mode.SUCCEED, Mode.FAIL));

    assertThat(result.isFailure()).isTrue();
    assertThat(itemExists("kernel_alpha", alpha)).isFalse();
    assertThat(outbox("kernel_alpha", alpha.toString())).isEmpty();
    assertThat(itemExists("kernel_beta", beta)).isTrue();
    assertThat(outbox("kernel_beta", beta.toString(), "BetaItemCreated")).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-KRN-151 K-47 a later exception in A does not undo B's committed change and outbox rows")
  void outerExceptionKeepsInner() {
    UUID alpha = UUID.randomUUID();
    UUID beta = UUID.randomUUID();

    assertThat(
            catchThrowable(
                () -> commandBus.send(new AlphaCallsBeta(alpha, beta, Mode.SUCCEED, Mode.THROW))))
        .isInstanceOf(FixtureFailure.class);

    assertThat(itemExists("kernel_alpha", alpha)).isFalse();
    assertThat(itemExists("kernel_beta", beta)).isTrue();
    assertThat(outbox("kernel_beta", beta.toString(), "BetaItemCreated")).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-KRN-152 K-47 a Failure of B rolls back only B; A receives the Failure and commits")
  void innerFailureRollsBackOnlyInner() {
    UUID alpha = UUID.randomUUID();
    UUID beta = UUID.randomUUID();

    Result<String> result =
        commandBus.send(new AlphaCallsBeta(alpha, beta, Mode.FAIL, Mode.SUCCEED));

    assertThat(result).isEqualTo(Result.success("beta-failure:" + BETA_REJECTED_CODE));
    assertThat(itemExists("kernel_beta", beta)).isFalse();
    assertThat(outbox("kernel_beta", beta.toString())).isEmpty();
    assertThat(itemExists("kernel_alpha", alpha)).isTrue();
    assertThat(outbox("kernel_alpha", alpha.toString(), "AlphaItemCreated")).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-KRN-153 K-47 a handler sending a command of its own module gets IllegalStateException")
  void ownModuleSendFails() {
    UUID id = UUID.randomUUID();

    commandBus.send(new AlphaCallsAlpha(id));

    assertThat(probe.thrown("own:" + id)).get().isInstanceOf(IllegalStateException.class);
    assertThat(itemExists("kernel_alpha", id)).isFalse();
  }

  @Test
  @DisplayName(
      "T-KRN-154 K-47 a nested ask joins the outer transaction (sees its uncommitted row) and returns the callee's Result; publish inside it throws IllegalStateException")
  void nestedAsk() {
    UUID beta = UUID.randomUUID();
    commandBus.send(new BetaCreateItem(beta, Mode.SUCCEED));
    UUID alpha = UUID.randomUUID();

    Result<String> result = commandBus.send(new AlphaAsksBeta(alpha, beta));

    assertThat(result).isEqualTo(Result.success("asked"));
    assertThat(probe.result("ask-exists:" + alpha)).contains(Result.success(true));
    // joined: the nested query sees the outer handler's uncommitted row (S5)
    assertThat(probe.result("ask-visible:" + alpha)).contains(Result.success(true));
    assertThat(probe.result("ask-publish:" + alpha))
        .contains(Result.success(IllegalStateException.class.getName()));
    assertThat(outbox("kernel_beta", beta.toString(), "BetaNoticed")).isEmpty();
    assertThat(itemExists("kernel_alpha", alpha)).isTrue();
  }

  @Test
  @DisplayName(
      "T-KRN-155 K-47 MessageContext (correlation, causation, actor) propagates unchanged into the nested send")
  void contextPropagates() {
    String key = fresh();

    commandBus.send(new AlphaContextProbe(key));

    MessageContext outer = probe.context("alpha:" + key).orElseThrow();
    MessageContext inner = probe.context("beta:" + key).orElseThrow();
    assertThat(probe.result("alpha:" + key)).contains(Result.success());
    assertThat(inner.correlationId()).isEqualTo(outer.correlationId());
    assertThat(inner.causationId()).isEqualTo(outer.causationId());
    assertThat(inner.actor()).isEqualTo(outer.actor());
  }
}
