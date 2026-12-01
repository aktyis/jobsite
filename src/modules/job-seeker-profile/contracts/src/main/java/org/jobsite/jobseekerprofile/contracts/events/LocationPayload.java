package org.jobsite.jobseekerprofile.contracts.events;

/**
 * A preferred location in {@link PreferencesPayload} (Event Map #6).
 *
 * @param governorate governorate code
 * @param locality locality code, may be {@code null}
 */
public record LocationPayload(String governorate, String locality) {}
