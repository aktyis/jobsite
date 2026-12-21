package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import java.util.UUID;

/** The seeker's decision on one suggestion of the current resume. */
public record ParseDecision(
    UUID fieldId,
    ResumeId resumeId,
    ParseDecisionType decision,
    String correctedValue,
    Instant decidedAt) {}
