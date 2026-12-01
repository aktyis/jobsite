package org.jobsite.jobposting.contracts.api;

/**
 * One group of {@link JobPostingAdminReader#countPublished} (package §9.3).
 *
 * @param groupKey group value (e.g. a governorate code or {@code WEST_BANK})
 * @param count number of postings
 */
public record GroupCountView(String groupKey, long count) {}
