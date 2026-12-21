package org.jobsite.jobseekerprofile.api.dto;

/** One entry of the {@code errors[]} problem extension, message in the caller's language. */
public record FieldError(String field, String code, String message) {}
