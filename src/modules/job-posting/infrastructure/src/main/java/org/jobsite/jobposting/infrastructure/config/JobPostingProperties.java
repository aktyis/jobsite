package org.jobsite.jobposting.infrastructure.config;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code jobsite.jobposting.*} (package §13). A cron of {@code -} disables the expiry job. */
@ConfigurationProperties("jobsite.jobposting")
public record JobPostingProperties(
    ZoneId zone, Expiry expiry, Batched employerPause, Batched retiredCodeFlag) {

  public JobPostingProperties {
    zone = zone == null ? ZoneId.of("Asia/Hebron") : zone;
    expiry = expiry == null ? new Expiry(null, 0) : expiry;
    employerPause = employerPause == null ? new Batched(null, 0) : employerPause;
    retiredCodeFlag = retiredCodeFlag == null ? new Batched(null, 0) : retiredCodeFlag;
  }

  /** The hourly expiry job. */
  public record Expiry(String cron, int batch) {
    public Expiry {
      cron = cron == null || cron.isBlank() ? "0 0 * * * *" : cron;
      batch = batch <= 0 ? 200 : batch;
    }

    public boolean enabled() {
      return !"-".equals(cron);
    }
  }

  /** A fixed-delay worker with a batch size. */
  public record Batched(Duration delay, int batch) {
    public Batched {
      delay = delay == null ? Duration.ofSeconds(30) : delay;
      batch = batch <= 0 ? 50 : batch;
    }
  }
}
