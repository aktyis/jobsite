package org.jobsite.notification.application.command;

import java.util.Map;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.PreferencesView;
import org.jobsite.notification.domain.model.TypePreference;

/** Changes the caller's preferences for some types; all or nothing (UC2). */
public record UpdateNotificationPreferences(
    Actor actor, Map<NotificationType, TypePreference> changes)
    implements Command<PreferencesView> {}
