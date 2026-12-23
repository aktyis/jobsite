package org.jobsite.notification.application.query;

import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateView;
import org.jobsite.notification.domain.policy.TemplateCatalogSpec;

/** The admin view of a template with the placeholders its key allows. */
public final class TemplateViews {

  private TemplateViews() {}

  public static TemplateView of(NotificationTemplate t) {
    return new TemplateView(
        t.key(),
        t.channel(),
        t.language(),
        t.subject(),
        t.body(),
        TemplateCatalogSpec.allowedParams(t.key()),
        t.updatedBy(),
        t.updatedAt());
  }
}
