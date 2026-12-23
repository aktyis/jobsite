package org.jobsite.backoffice.api.dto;

import java.util.List;

/** A setting with its history, newest first. */
public record SettingDetailResponse(SettingResponse setting, List<SettingChangeResponse> history) {}
