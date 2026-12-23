package org.jobsite.notification.application.query;

import java.util.Map;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.RenderedMessage;
import org.jobsite.notification.domain.model.TemplateKey;

/** Renders a stored template with sample parameters (UC4, ADMIN). */
public record PreviewTemplate(
    Actor actor,
    TemplateKey key,
    Channel channel,
    Language language,
    Map<String, String> sampleParams)
    implements Query<RenderedMessage> {}
