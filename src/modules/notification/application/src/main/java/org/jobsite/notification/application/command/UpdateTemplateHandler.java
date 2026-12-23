package org.jobsite.notification.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.application.query.TemplateViews;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateView;
import org.jobsite.notification.domain.policy.TemplateCatalogSpec;

/** US-67: an administrator edits the text of one template version. */
public final class UpdateTemplateHandler implements CommandHandler<UpdateTemplate, TemplateView> {

  private final CommandDependencies d;

  public UpdateTemplateHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<UpdateTemplate> commandType() {
    return UpdateTemplate.class;
  }

  @Override
  public Result<TemplateView> handle(UpdateTemplate command) {
    Optional<NotificationTemplate> found =
        d.templates().find(command.key(), command.channel(), command.language());
    if (found.isEmpty()) {
      return Result.failure(NotificationErrors.templateNotFound());
    }
    NotificationTemplate template = found.get();
    Result<Void> updated =
        template.update(
            command.subject(),
            command.body(),
            TemplateCatalogSpec.allowedParams(command.key()),
            command.actor().userAccountId(),
            d.clock().instant());
    if (updated.isFailure()) {
      return Result.failure(updated.error());
    }
    d.templates().save(template);
    return Result.success(TemplateViews.of(template));
  }
}
