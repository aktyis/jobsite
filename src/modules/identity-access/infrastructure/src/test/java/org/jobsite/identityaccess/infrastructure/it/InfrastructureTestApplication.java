package org.jobsite.identityaccess.infrastructure.it;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.infrastructure.config.IdentityAccessModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Builder-owned composition root of the BC-01 infrastructure tests: kernel infrastructure plus
 * {@link IdentityAccessModuleConfiguration} (no api layer) on the singleton PostgreSQL container, a
 * {@link MutableClock} and a fixed OTP code.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({KernelInfrastructureConfiguration.class, IdentityAccessModuleConfiguration.class})
public class InfrastructureTestApplication {

  /** Code of every OTP generated in these tests. */
  public static final String CODE = "123456";

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  @Primary
  OtpCodeGenerator fixedOtpCodeGenerator() {
    return () -> new OtpCode(CODE);
  }
}
