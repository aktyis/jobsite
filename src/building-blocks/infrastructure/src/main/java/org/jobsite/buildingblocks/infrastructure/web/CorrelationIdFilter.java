package org.jobsite.buildingblocks.infrastructure.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Accepts the request header {@code X-Correlation-Id} (a UUID) or generates one, makes it available
 * to the buses ({@link RequestCorrelation}), the log ({@code MDC correlationId}) and the problem
 * body, and echoes it in the response (Foundations §3.6, K-44). Runs before the security filter
 * chain, so 401/403 responses carry it too.
 */
public final class CorrelationIdFilter extends OncePerRequestFilter {

  /** MDC key. */
  public static final String MDC_KEY = "correlationId";

  private static final Pattern UUID_TEXT =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  private final IdGenerator ids;

  /** Uses {@code ids} for generated correlation ids. */
  public CorrelationIdFilter(IdGenerator ids) {
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String incoming = request.getHeader(RequestCorrelation.HEADER);
    UUID correlationId =
        incoming != null && UUID_TEXT.matcher(incoming.strip()).matches()
            ? UUID.fromString(incoming.strip())
            : ids.newUuid();
    request.setAttribute(RequestCorrelation.ATTRIBUTE, correlationId);
    response.setHeader(RequestCorrelation.HEADER, correlationId.toString());
    RequestCorrelation.set(correlationId);
    MDC.put(MDC_KEY, correlationId.toString());
    try {
      chain.doFilter(request, response);
    } finally {
      RequestCorrelation.clear();
      MDC.remove(MDC_KEY);
    }
  }
}
