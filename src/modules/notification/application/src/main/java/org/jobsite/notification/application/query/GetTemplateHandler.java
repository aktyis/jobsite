package org.jobsite.notification.application.query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateView;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;

/** US-67: the versions of one key; an unknown key is NOT_FOUND. */
public final class GetTemplateHandler implements QueryHandler<GetTemplate, List<TemplateView>> {

  private final NotificationTemplateRepository templates;

  public GetTemplateHandler(NotificationTemplateRepository templates) {
    this.templates = Objects.requireNonNull(templates, "templates");
  }

  @Override
  public Class<GetTemplate> queryType() {
    return GetTemplate.class;
  }

  @Override
  public Result<List<TemplateView>> handle(GetTemplate query) {
    List<NotificationTemplate> found = templates.findByKey(query.key());
    if (found.isEmpty()) {
      return Result.failure(NotificationErrors.templateNotFound());
    }
    return Result.success(
        found.stream()
            .sorted(
                Comparator.comparing(NotificationTemplate::channel)
                    .thenComparing(NotificationTemplate::language))
            .map(TemplateViews::of)
            .toList());
  }
}
