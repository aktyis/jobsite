package org.jobsite.content.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * BC-06 REST layer (Foundations §3.1 fixed class): controllers and the module's problem mapping.
 */
@Configuration(proxyBeanMethods = false)
@Import({
  NewsController.class,
  HelpController.class,
  AdminFeedbackController.class,
  CacheEvictionController.class,
  ContentProblemAdvice.class
})
public class ContentApiConfiguration {}
