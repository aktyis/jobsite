package org.jobsite.jobseekerprofile.api.dto;

import java.time.Instant;
import java.util.UUID;

/** Answer of {@code POST /job-seekers/me/resume}. */
public record ResumeResponse(UUID resumeId, String fileType, Instant uploadedAt) {}
