package org.jobsite.buildingblocks.infrastructure.web;

import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Web beans of the kernel (Foundations §3.6, §9): correlation-id filter, problem factory and
 * problem+json advice. Imported by {@code KernelInfrastructureConfiguration}.
 */
@Configuration(proxyBeanMethods = false)
public class WebConfiguration {

  /** Before Spring Security (order -100), so every response carries the correlation id. */
  public static final int CORRELATION_FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

  @Bean
  FilterRegistrationBean<CorrelationIdFilter> correlationIdFilter(IdGenerator ids) {
    FilterRegistrationBean<CorrelationIdFilter> registration =
        new FilterRegistrationBean<>(new CorrelationIdFilter(ids));
    registration.setOrder(CORRELATION_FILTER_ORDER);
    registration.addUrlPatterns("/*");
    return registration;
  }

  @Bean
  ProblemFactory problemFactory(MessageSource messageSource, IdGenerator ids) {
    return new ProblemFactory(messageSource, ids);
  }

  @Bean
  ProblemDetailsAdvice problemDetailsAdvice(ProblemFactory problems, CurrentUser currentUser) {
    return new ProblemDetailsAdvice(problems, currentUser);
  }
}
