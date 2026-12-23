package org.jobsite.notification.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.PreferencesView;

/** The caller's effective preferences (UC2). */
public record GetNotificationPreferences(Actor actor) implements Query<PreferencesView> {}
