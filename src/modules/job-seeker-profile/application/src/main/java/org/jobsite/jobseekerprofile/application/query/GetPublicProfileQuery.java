package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;

/** The public page behind a link token (US-15). */
public record GetPublicProfileQuery(String token) implements Query<PublicProfileDto> {}
