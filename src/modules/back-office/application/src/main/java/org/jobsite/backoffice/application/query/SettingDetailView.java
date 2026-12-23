package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.backoffice.domain.model.SettingChange;

/** A setting and its history, newest first. */
public record SettingDetailView(SettingView setting, List<SettingChange> history) {}
