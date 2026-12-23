package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A template version with the placeholders its key allows. */
public record TemplateView(
    TemplateKey key,
    Channel channel,
    Language language,
    String subject,
    String body,
    Set<String> allowedParams,
    UserAccountId updatedBy,
    Instant updatedAt) {}
