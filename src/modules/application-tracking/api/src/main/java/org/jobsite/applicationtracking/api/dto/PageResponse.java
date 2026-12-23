package org.jobsite.applicationtracking.api.dto;

import java.util.List;

/** Page of results (Foundations section 3.6). */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems) {}
