package org.jobsite.taxonomy.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * BC-02 REST layer (Foundations §3.1 fixed class): controllers and the module's problem mapping.
 */
@Configuration(proxyBeanMethods = false)
@Import({
  TaxonomyReadController.class,
  TaxonomyAdminController.class,
  TaxonomyCsvController.class,
  TaxonomyProblemAdvice.class
})
public class TaxonomyApiConfiguration {}
