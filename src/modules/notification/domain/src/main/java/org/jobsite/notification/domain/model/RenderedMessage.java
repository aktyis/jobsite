package org.jobsite.notification.domain.model;

/** A template with its parameters filled in; the subject is null for SMS. */
public record RenderedMessage(String subject, String body) {}
