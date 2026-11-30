package org.jobsite.archfixture.good.alpha.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration(proxyBeanMethods = false)
@Import(AlphaController.class)
public class AlphaApiConfiguration {}
