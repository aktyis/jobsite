package org.jobsite.jobseekerprofile.api.dto;

import java.util.List;

/** One page of results. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems) {}
