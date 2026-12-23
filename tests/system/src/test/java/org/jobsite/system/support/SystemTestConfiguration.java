package org.jobsite.system.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.OpenSearchTestContainer;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * What the system tests add to the real {@code JobSiteApplication}: the singleton PostgreSQL
 * container ({@code @ServiceConnection}), the singleton OpenSearch container (BC-12, P06; sets
 * {@code jobsite.opensearch.url}), the upstream stand-ins ({@link UpstreamStandIns}) and two
 * external-port overrides that the kernel allows as {@code @Primary} beans (review N6): a {@link
 * MutableClock} starting at the real current time (to cross the IAM 60-minute grace period), and a
 * fixed OTP generator (the SMS gateway is an external system; the code is otherwise unreadable).
 */
@TestConfiguration(proxyBeanMethods = false)
@ImportTestcontainers({PostgresTestContainer.class, OpenSearchTestContainer.class})
@Import(UpstreamStandIns.class)
public class SystemTestConfiguration {

  /** Code of every OTP generated in the system tests. */
  public static final String OTP = "123456";

  @Bean
  @Primary
  MutableClock systemTestClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  @Primary
  OtpCodeGenerator systemTestOtpCodeGenerator() {
    return () -> new OtpCode(OTP);
  }
}
