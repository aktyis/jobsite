package org.jobsite.jobseekerprofile.infrastructure.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code jobsite.jobseeker.*} (package §11, seam TS-13).
 *
 * @param publicProfileBaseUrl base of the public profile links
 * @param registration links shown with a 409 on registration
 * @param deletion AccountDeletion timeouts (Q-BC04-PL-02)
 * @param retiredSkillWorkerInterval delay between retired-skill worker runs
 */
@ConfigurationProperties("jobsite.jobseeker")
public record JobSeekerProfileProperties(
    @DefaultValue("http://localhost:8080") URI publicProfileBaseUrl,
    @DefaultValue Registration registration,
    @DefaultValue Deletion deletion,
    @DefaultValue("PT1M") Duration retiredSkillWorkerInterval) {

  /** Login and recovery links of the 409 problem (package §12). */
  public record Registration(
      @DefaultValue("/login") String loginUrl,
      @DefaultValue("/account-recovery") String recoveryUrl) {}

  /** AccountDeletion timeouts. */
  public record Deletion(
      @DefaultValue("PT72H") Duration ackTimeout,
      @DefaultValue("PT24H") Duration retryInterval,
      @DefaultValue("P7D") Duration escalateAfter,
      @DefaultValue("P30D") Duration legalDeadline,
      @DefaultValue("PT15M") Duration reconcileInterval) {}
}
