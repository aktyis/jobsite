package org.jobsite.partnerintegration.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code jobsite.partner.import.*} (slice plan rule 10; {@code import} is a Java keyword). */
@ConfigurationProperties("jobsite.partner.import")
public record PartnerIntegrationProperties(
    @DefaultValue("PT30M") Duration stuckAfter,
    @DefaultValue("PT10S") Duration workerDelay,
    @DefaultValue("10485760") long maxBytes,
    @DefaultValue("5000") int maxRows) {}
