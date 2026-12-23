package org.jobsite.notification.application.query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateView;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;

/** US-67: every template version, by key, channel and language. */
public final class ListTemplatesHandler implements QueryHandler<ListTemplates, List<TemplateView>> {

  private final NotificationTemplateRepository templates;

  public ListTemplatesHandler(NotificationTemplateRepository templates) {
    this.templates = Objects.requireNonNull(templates, "templates");
  }

  @Override
  public Class<ListTemplates> queryType() {
    return ListTemplates.class;
  }

  @Override
  public Result<List<TemplateView>> handle(ListTemplates query) {
    return Result.success(
        templates.findAll().stream()
            .sorted(
                Comparator.comparing((NotificationTemplate t) -> t.key().value())
                    .thenComparing(NotificationTemplate::channel)
                    .thenComparing(NotificationTemplate::language))
            .map(TemplateViews::of)
            .toList());
  }
}
