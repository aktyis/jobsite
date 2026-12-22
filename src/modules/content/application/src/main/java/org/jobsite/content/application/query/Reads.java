package org.jobsite.content.application.query;

import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;

/**
 * Shared handler helpers: degradation and input checks (slice plan S1, S2).
 *
 * <p>P3-KERNEL-NONTX-QUERY: every query handler that reads through the {@code ContentReader} (CMS,
 * possibly HTTP; cache in memory) is a {@code NonTransactionalQueryHandler}, so no pooled DB
 * connection is held during the CMS call. Such a handler must not touch the database at all (no
 * write would be rolled back, review KERNEL-W3 S5). The help feedback queries read BC-06's own
 * tables and stay plain {@code QueryHandler}s in the bus's read-only transaction. A future handler
 * that needs both asks a transactional query of this module for the DB part.
 */
public final class Reads {

  public static final int MAX_KEYWORD = 100;
  public static final int MAX_LIMIT = 20;
  public static final int MAX_PAGE_SIZE = 100;
  public static final int MAX_FILTER = 100;

  /** Deepest result reachable by paging: page × size must stay below this (code review B-2). */
  public static final long MAX_OFFSET = 10_000;

  private Reads() {}

  /** Runs a read; CMS down with a cold cache becomes {@code CONTENT_SOURCE_UNAVAILABLE}. */
  public static <T> Result<T> guarded(Supplier<Result<T>> read) {
    try {
      return read.get();
    } catch (ContentSourceUnavailableException e) {
      return Result.failure(ContentErrors.sourceUnavailable());
    }
  }

  /** The trimmed keyword ({@code null} stays {@code null}). */
  static String keyword(String q) {
    return q == null ? null : q.strip();
  }

  /** {@code null} when the input is valid, else the failure. */
  static <T> Result<T> checkSearch(String q, Language lang, int page, int size) {
    if (lang == null) {
      return Result.failure(ContentErrors.invalidQuery("lang is required"));
    }
    if (q != null && (q.isBlank() || q.strip().length() > MAX_KEYWORD)) {
      return Result.failure(ContentErrors.invalidQuery("q must be 1-100 characters"));
    }
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE || (long) page * size >= MAX_OFFSET) {
      return Result.failure(
          ContentErrors.invalidQuery("page >= 0, 1 <= size <= 100 and page * size < 10000"));
    }
    return null;
  }

  /** {@code null} when an optional free-text filter is at most 100 characters, else the failure. */
  static <T> Result<T> checkFilter(String value, String name) {
    if (value != null && value.strip().length() > MAX_FILTER) {
      return Result.failure(ContentErrors.invalidQuery(name + " must be at most 100 characters"));
    }
    return null;
  }

  /** A filter value stripped; blank becomes {@code null}. */
  static String filter(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  /** {@code null} when lang and limit are valid, else the failure. */
  static <T> Result<T> checkLimit(Language lang, int limit) {
    if (lang == null) {
      return Result.failure(ContentErrors.invalidQuery("lang is required"));
    }
    if (limit < 1 || limit > MAX_LIMIT) {
      return Result.failure(ContentErrors.invalidQuery("limit must be 1-20"));
    }
    return null;
  }
}
