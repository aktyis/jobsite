package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** One setting with its history. */
public record GetSystemSetting(SettingKey key, Actor actor) implements Query<SettingDetailView> {}
