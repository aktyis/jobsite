package org.jobsite.notification.api.dto;

/** PUT /notification-preferences/me/sms-opt-in. */
public record SmsOptInRequest(Boolean optIn) {}
