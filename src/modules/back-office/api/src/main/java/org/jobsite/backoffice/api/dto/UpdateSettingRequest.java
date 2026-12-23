package org.jobsite.backoffice.api.dto;

/** New value of a setting and an optional reason. */
public record UpdateSettingRequest(String value, String reason) {}
