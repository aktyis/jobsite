package org.jobsite.notification.api.dto;

/** PUT /admin/notification-templates/{key}/{channel}/{language}; the subject is not used by SMS. */
public record UpdateTemplateRequest(String subject, String body) {}
