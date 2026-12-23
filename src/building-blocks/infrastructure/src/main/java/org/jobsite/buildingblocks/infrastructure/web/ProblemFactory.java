package org.jobsite.buildingblocks.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * Builds the problem body of Foundations §9.2: {@code type = urn:jobsite:problem:<code>}, {@code
 * title}, {@code status}, localized {@code detail}, {@code instance}, and the extension members
 * {@code code} and {@code correlationId}.
 *
 * <p>{@code detail} is resolved by code and {@code Accept-Language} ({@code ar} or {@code en},
 * default {@code en}) from the application's {@code messages_{en,ar}.properties}, then from the
 * kernel's own bundle (texts of the {@code COMMON_*} codes), then falls back to the given message.
 */
public final class ProblemFactory {

  /** Prefix of the problem {@code type}. */
  public static final String TYPE_PREFIX = "urn:jobsite:problem:";

  private static final Locale ARABIC = Locale.forLanguageTag("ar");

  private final MessageSource applicationMessages;
  private final ResourceBundleMessageSource kernelMessages;
  private final IdGenerator ids;

  /** Uses the application's {@link MessageSource} first, then the kernel bundle. */
  public ProblemFactory(MessageSource applicationMessages, IdGenerator ids) {
    this.applicationMessages = Objects.requireNonNull(applicationMessages, "applicationMessages");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.kernelMessages = new ResourceBundleMessageSource();
    kernelMessages.setBasename("org/jobsite/buildingblocks/infrastructure/kernel-messages");
    kernelMessages.setDefaultEncoding("UTF-8");
    kernelMessages.setFallbackToSystemLocale(false);
  }

  /** The HTTP status of an error kind (§9.1). */
  public static HttpStatus statusOf(ErrorKind kind) {
    return switch (kind) {
      case VALIDATION -> HttpStatus.BAD_REQUEST;
      case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
      case FORBIDDEN -> HttpStatus.FORBIDDEN;
      case NOT_FOUND -> HttpStatus.NOT_FOUND;
      case CONFLICT, INVALID_STATE -> HttpStatus.CONFLICT;
      case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
      case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
    };
  }

  /** The problem body for {@code code}; {@code fallbackMessage} is used if no text exists. */
  public ProblemDetail problem(
      HttpStatusCode status, String code, String fallbackMessage, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(status, detail(code, fallbackMessage, request));
    problem.setType(URI.create(TYPE_PREFIX + code));
    HttpStatus known = HttpStatus.resolve(status.value());
    problem.setTitle(known != null ? known.getReasonPhrase() : "Error");
    if (request != null) {
      instance(request).ifPresent(problem::setInstance);
    }
    problem.setProperty("code", code);
    problem.setProperty("correlationId", correlationId(request).toString());
    return problem;
  }

  /** {@link #problem} wrapped in a response with {@code Content-Type: application/problem+json}. */
  public ResponseEntity<Object> response(
      HttpStatusCode status,
      String code,
      String fallbackMessage,
      HttpServletRequest request,
      HttpHeaders headers) {
    HttpHeaders out = new HttpHeaders();
    if (headers != null) {
      out.putAll(headers);
    }
    out.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
    return new ResponseEntity<>(problem(status, code, fallbackMessage, request), out, status);
  }

  /** The correlation id of the request (attribute, current thread, or a new one). */
  public UUID correlationId(HttpServletRequest request) {
    if (request != null && request.getAttribute(RequestCorrelation.ATTRIBUTE) instanceof UUID id) {
      return id;
    }
    return RequestCorrelation.current().orElseGet(ids::newUuid);
  }

  private String detail(String code, String fallbackMessage, HttpServletRequest request) {
    Locale locale = locale(request);
    String text = applicationMessages.getMessage(code, null, null, locale);
    if (text == null) {
      text = kernelMessages.getMessage(code, null, null, locale);
    }
    return text != null ? text : fallbackMessage;
  }

  /** {@code ar} if the client prefers Arabic over English, otherwise {@code en} (§9.2). */
  static Locale locale(HttpServletRequest request) {
    if (request == null || request.getHeader(HttpHeaders.ACCEPT_LANGUAGE) == null) {
      return Locale.ENGLISH;
    }
    for (Locale candidate : Collections.list(request.getLocales())) {
      String language = candidate.getLanguage();
      if ("ar".equals(language)) {
        return ARABIC;
      }
      if ("en".equals(language)) {
        return Locale.ENGLISH;
      }
    }
    return Locale.ENGLISH;
  }

  private static java.util.Optional<URI> instance(HttpServletRequest request) {
    try {
      return java.util.Optional.of(new URI(null, null, request.getRequestURI(), null));
    } catch (URISyntaxException e) {
      return java.util.Optional.empty();
    }
  }
}
