package org.jobsite.notification.application.query;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.RenderedMessage;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;
import org.jobsite.notification.domain.service.TemplateRenderer;

/** US-67 AC1: the admin sees the rendered text before relying on it. */
public final class PreviewTemplateHandler
    implements QueryHandler<PreviewTemplate, RenderedMessage> {

  private final NotificationTemplateRepository templates;
  private final TemplateRenderer renderer = new TemplateRenderer();

  public PreviewTemplateHandler(NotificationTemplateRepository templates) {
    this.templates = Objects.requireNonNull(templates, "templates");
  }

  @Override
  public Class<PreviewTemplate> queryType() {
    return PreviewTemplate.class;
  }

  @Override
  public Result<RenderedMessage> handle(PreviewTemplate query) {
    return templates
        .find(query.key(), query.channel(), query.language())
        .map(
            t -> renderer.render(t, query.sampleParams() == null ? Map.of() : query.sampleParams()))
        .orElseGet(() -> Result.failure(NotificationErrors.templateNotFound()));
  }
}
