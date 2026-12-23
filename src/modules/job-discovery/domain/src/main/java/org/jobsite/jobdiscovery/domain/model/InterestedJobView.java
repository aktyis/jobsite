package org.jobsite.jobdiscovery.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A saved job as listed in the Interested List (package 10). */
public record InterestedJobView(
    UUID jobPostingId,
    String title,
    String companyName,
    String status,
    boolean available,
    boolean expired,
    LocalDate deadline,
    Instant savedAt) {}
