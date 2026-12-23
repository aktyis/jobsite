package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.TemplateView;

/** An administrator edits the text of a template version (UC4). */
public record UpdateTemplate(
    Actor actor, TemplateKey key, Channel channel, Language language, String subject, String body)
    implements Command<TemplateView> {}
