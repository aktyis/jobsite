package org.jobsite.content.api;

import java.time.Duration;
import java.util.Locale;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/** Shared controller helpers: language resolution, enum parsing, public cache headers. */
final class ContentResponses {

  private static final CacheControl PUBLIC_60S =
      CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic();

  private ContentResponses() {}

  /** 200 with {@code Cache-Control: public, max-age=60}, or the failure as problem+json. */
  static <T> ResponseEntity<?> publicOk(Result<T> result, Function<T, ?> mapper) {
    return ResponseEntity.ok().cacheControl(PUBLIC_60S).body(mapper.apply(value(result)));
  }

  static <T> T value(Result<T> result) {
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    return result.value();
  }

  static RuntimeException invalid(String message) {
    return new ResultFailureException(ContentErrors.invalidQuery(message));
  }

  /**
   * {@code lang} parameter, else the first ar/en tag of {@code Accept-Language}, else AR. An
   * unsupported {@code lang} parameter is {@code CONTENT_INVALID_QUERY}.
   */
  static Language language(String lang, String acceptLanguage) {
    if (lang != null) {
      Result<Language> parsed = Language.of(lang.strip());
      if (parsed.isFailure()) {
        throw invalid("lang must be ar or en");
      }
      return parsed.value();
    }
    if (acceptLanguage != null) {
      for (String part : acceptLanguage.split(",", -1)) {
        String tag = part.strip();
        int semi = tag.indexOf(';');
        if (semi >= 0) {
          tag = tag.substring(0, semi).strip();
        }
        int dash = tag.indexOf('-');
        if (dash >= 0) {
          tag = tag.substring(0, dash);
        }
        Result<Language> parsed = Language.of(tag.toLowerCase(Locale.ROOT));
        if (parsed.isSuccess()) {
          return parsed.value();
        }
      }
    }
    return Language.AR;
  }

  /**
   * Optional enum parameter by name (case-insensitive); unknown is {@code CONTENT_INVALID_QUERY}.
   */
  static <E extends Enum<E>> E enumParam(Class<E> type, String value, String name) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw invalid("unknown " + name);
    }
  }
}
