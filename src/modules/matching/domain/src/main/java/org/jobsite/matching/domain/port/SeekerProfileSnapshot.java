package org.jobsite.matching.domain.port;

import org.jobsite.matching.domain.model.SeekerMatchingProfile;

/** A seeker profile as BC-09 answers it now. */
public record SeekerProfileSnapshot(SeekerMatchingProfile profile, int profileVersion) {}
