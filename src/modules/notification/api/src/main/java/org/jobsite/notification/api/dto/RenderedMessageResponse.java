package org.jobsite.notification.api.dto;

/** A rendered template preview; the subject is null for SMS. */
public record RenderedMessageResponse(String subject, String body) {}
