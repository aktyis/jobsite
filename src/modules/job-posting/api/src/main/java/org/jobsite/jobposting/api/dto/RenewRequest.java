package org.jobsite.jobposting.api.dto;

import java.time.LocalDate;

/** Body of POST {@code /{id}/renew}. */
public record RenewRequest(LocalDate newDeadline, Boolean autoClose) {}
