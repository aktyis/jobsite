package org.jobsite.applicationtracking.api.dto;

/** Body of the employer status change; the value is an {@code ApplicationStatus} name. */
public record ChangeStatusRequest(String status) {}
