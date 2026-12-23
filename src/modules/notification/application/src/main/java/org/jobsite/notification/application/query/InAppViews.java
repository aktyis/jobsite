package org.jobsite.notification.application.query;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationView;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.policy.NotificationCatalog;
import org.jobsite.notification.domain.policy.ReasonTextCatalog;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;
import org.jobsite.notification.domain.service.TemplateRenderer;

/** Renders stored in-app items in the requested language. */
public final class InAppViews {

  private final NotificationTemplateRepository templates;
  private final TemplateRenderer renderer = new TemplateRenderer();

  public InAppViews(NotificationTemplateRepository templates) {
    this.templates = templates;
  }

  /** The view of one item; a missing template gives an empty title and body, not an error. */
  public InAppNotificationView view(InAppNotification item, Language language) {
    NotificationCatalog.Entry entry = NotificationCatalog.of(item.type());
    Language lang = language == null ? Language.AR : language;
    Optional<NotificationTemplate> template = template(entry, lang);
    String title = "";
    String body = "";
    if (template.isPresent()) {
      Map<String, String> params = ReasonTextCatalog.forRendering(item.type(), item.params(), lang);
      var rendered = renderer.renderLenient(template.get(), params);
      title = rendered.subject() == null ? "" : rendered.subject();
      body = rendered.body();
    }
    return new InAppNotificationView(
        item.id().value(),
        item.type().name(),
        item.category().name(),
        title,
        body,
        actionPath(item),
        item.createdAt(),
        item.readAt());
  }

  private Optional<NotificationTemplate> template(NotificationCatalog.Entry entry, Language lang) {
    Optional<NotificationTemplate> found =
        templates.find(entry.templateKey(), Channel.IN_APP, lang);
    if (found.isPresent()) {
      return found;
    }
    for (Language other : List.of(Language.AR, Language.EN)) {
      found = templates.find(entry.templateKey(), Channel.IN_APP, other);
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  /** The catalog path with {jobPostingId} and {applicationId} filled from the params. */
  static String actionPath(InAppNotification item) {
    String path = item.actionPath();
    if (path == null) {
      return null;
    }
    Map<String, String> params = new HashMap<>(item.params());
    for (Map.Entry<String, String> e : params.entrySet()) {
      path = path.replace("{" + e.getKey() + "}", e.getValue());
    }
    return path;
  }
}
