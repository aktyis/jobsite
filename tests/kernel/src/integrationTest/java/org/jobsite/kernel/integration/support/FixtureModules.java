package org.jobsite.kernel.integration.support;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaItemCreated;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaStepped;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Three test-only modules wired the way a real {@code <Pkg>ModuleConfiguration} does it
 * (Foundations §5.6, §5.8): a {@link ModuleDescriptor} per module (drives Flyway and outbox/inbox
 * polling) and a {@link HandlerSet} per module (collected by the buses and the inbox processor).
 *
 * <ul>
 *   <li>kernel-alpha: publisher; command handlers only.
 *   <li>kernel-beta: command and query handlers (nested-call target); subscribers {@value
 *       #BETA_ON_CREATED}, {@value #BETA_AUDIT_CREATED} (same event, same module) and {@value
 *       #BETA_ON_STEPPED}.
 *   <li>kernel-gamma: subscribers {@value #GAMMA_ON_CREATED} and {@value #GAMMA_ON_STEPPED}.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class FixtureModules {

  public static final ModuleId ALPHA = new ModuleId("kernel-alpha");
  public static final ModuleId BETA = new ModuleId("kernel-beta");
  public static final ModuleId GAMMA = new ModuleId("kernel-gamma");

  public static final String BETA_ON_CREATED = "kernel-beta.OnAlphaItemCreated";
  public static final String BETA_AUDIT_CREATED = "kernel-beta.AuditAlphaItemCreated";
  public static final String BETA_ON_STEPPED = "kernel-beta.OnAlphaStepped";
  public static final String GAMMA_ON_CREATED = "kernel-gamma.OnAlphaItemCreated";
  public static final String GAMMA_ON_STEPPED = "kernel-gamma.OnAlphaStepped";

  public static final String ALPHA_REJECTED_CODE = AlphaHandlers.REJECTED_CODE;
  public static final String BETA_REJECTED_CODE = BetaHandlers.REJECTED_CODE;
  public static final String SUBSCRIBER_REJECTED_CODE = ScriptedEventHandler.REJECTED_CODE;

  @Bean
  ModuleDescriptor kernelAlphaModule() {
    return new ModuleDescriptor(ALPHA, "classpath:db/migration/kernel_alpha");
  }

  @Bean
  ModuleDescriptor kernelBetaModule() {
    return new ModuleDescriptor(BETA, "classpath:db/migration/kernel_beta");
  }

  @Bean
  ModuleDescriptor kernelGammaModule() {
    return new ModuleDescriptor(GAMMA, "classpath:db/migration/kernel_gamma");
  }

  @Bean
  HandlerScript handlerScript() {
    return new HandlerScript();
  }

  @Bean
  ContextProbe contextProbe() {
    return new ContextProbe();
  }

  @Bean
  HandlerSet kernelAlphaHandlers(
      JdbcClient jdbc,
      EventPublisherFactory publishers,
      MessageContextHolder contexts,
      ObjectProvider<CommandBus> commandBus,
      ObjectProvider<QueryBus> queryBus,
      ContextProbe probe) {
    AlphaHandlers alpha =
        new AlphaHandlers(jdbc, publishers.forModule(ALPHA), contexts, commandBus, queryBus, probe);
    return new HandlerSet(ALPHA, alpha.all(), List.of(), List.of());
  }

  @Bean
  HandlerSet kernelBetaHandlers(
      JdbcClient jdbc,
      EventPublisherFactory publishers,
      MessageContextHolder contexts,
      HandlerScript script,
      ContextProbe probe) {
    var events = publishers.forModule(BETA);
    BetaHandlers beta = new BetaHandlers(jdbc, events, contexts, probe);
    List<IntegrationEventHandler<?>> subscribers =
        List.of(
            new ScriptedEventHandler<>(
                AlphaItemCreated.class,
                BETA_ON_CREATED,
                "kernel_beta",
                e -> 0,
                jdbc,
                events,
                contexts,
                script,
                probe),
            new ScriptedEventHandler<>(
                AlphaItemCreated.class,
                BETA_AUDIT_CREATED,
                "kernel_beta",
                e -> 0,
                jdbc,
                events,
                contexts,
                script,
                probe),
            new ScriptedEventHandler<>(
                AlphaStepped.class,
                BETA_ON_STEPPED,
                "kernel_beta",
                AlphaStepped::step,
                jdbc,
                events,
                contexts,
                script,
                probe));
    return new HandlerSet(BETA, beta.commands(), beta.queries(), subscribers);
  }

  @Bean
  HandlerSet kernelGammaHandlers(
      JdbcClient jdbc,
      EventPublisherFactory publishers,
      MessageContextHolder contexts,
      HandlerScript script,
      ContextProbe probe) {
    var events = publishers.forModule(GAMMA);
    List<IntegrationEventHandler<?>> subscribers =
        List.of(
            new ScriptedEventHandler<>(
                AlphaItemCreated.class,
                GAMMA_ON_CREATED,
                "kernel_gamma",
                e -> 0,
                jdbc,
                events,
                contexts,
                script,
                probe),
            new ScriptedEventHandler<>(
                AlphaStepped.class,
                GAMMA_ON_STEPPED,
                "kernel_gamma",
                AlphaStepped::step,
                jdbc,
                events,
                contexts,
                script,
                probe));
    return new HandlerSet(GAMMA, List.of(), List.of(), subscribers);
  }
}
