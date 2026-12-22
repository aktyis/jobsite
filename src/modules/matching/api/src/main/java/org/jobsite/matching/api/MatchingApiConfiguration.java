package org.jobsite.matching.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-11 (Foundations §3.6). */
@Configuration(proxyBeanMethods = false)
@Import({
  SeekerRecommendationController.class,
  JobPostingMatchingController.class,
  EmployerMatchingController.class,
  CandidateSearchController.class
})
public class MatchingApiConfiguration {}
