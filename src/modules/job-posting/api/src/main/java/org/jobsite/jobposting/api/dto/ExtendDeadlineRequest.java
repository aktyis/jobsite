package org.jobsite.jobposting.api.dto;

import java.time.LocalDate;

/** Body of PUT {@code /{id}/deadline}. */
public record ExtendDeadlineRequest(LocalDate newDeadline) {}
