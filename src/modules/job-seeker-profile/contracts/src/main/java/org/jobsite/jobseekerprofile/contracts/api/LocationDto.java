package org.jobsite.jobseekerprofile.contracts.api;

/**
 * A location (package §9.3).
 *
 * @param governorate governorate code
 * @param locality locality code, may be {@code null}
 */
public record LocationDto(String governorate, String locality) {}
