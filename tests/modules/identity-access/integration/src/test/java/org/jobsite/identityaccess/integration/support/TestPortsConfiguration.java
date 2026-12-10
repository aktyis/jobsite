package org.jobsite.identityaccess.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.infrastructure.adapter.LocalExternalIdentityProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Port overrides for the integration tests (Foundations KernelInfrastructureConfiguration note:
 * tests declare their own {@code @Primary} beans): a {@link MutableClock} starting at the real
 * current time (so the monthly {@code access_log_entry} partitions and the relay behave normally),
 * a {@link RecordingMessageSender} (instead of {@code LoggingMessageSender}, so tests read the
 * codes without log scraping) and a fixed OTP generator. The IdP stays the real {@code
 * LocalExternalIdentityProvider} ({@code jobsite.adapters.identity-provider=stub}), wrapped in an
 * {@link OutageSwitchExternalIdentityProvider} that delegates unchanged unless a test simulates an
 * outage (T-BC01-I14, G-W1).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestPortsConfiguration {

  /** Code of every OTP generated in the integration tests. */
  public static final String CODE = "123456";

  /** The only {@code @Primary} {@link java.time.Clock}: a {@link MutableClock} is a Clock. */
  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  /** The only {@code @Primary} {@code IdentityMessageSender}. */
  @Bean
  @Primary
  RecordingMessageSender recordingMessageSender() {
    return new RecordingMessageSender();
  }

  @Bean
  @Primary
  OtpCodeGenerator fixedOtpCodeGenerator() {
    return () -> new OtpCode(CODE);
  }

  /**
   * Stub mode only: the {@code @Primary} port the module uses, delegating to the real local adapter
   * (whose own bean still backs the JWT decoder).
   */
  @Bean
  @Primary
  @ConditionalOnProperty(
      name = "jobsite.adapters.identity-provider",
      havingValue = "stub",
      matchIfMissing = true)
  OutageSwitchExternalIdentityProvider outageSwitchExternalIdentityProvider(
      LocalExternalIdentityProvider local) {
    return new OutageSwitchExternalIdentityProvider(local);
  }
}
