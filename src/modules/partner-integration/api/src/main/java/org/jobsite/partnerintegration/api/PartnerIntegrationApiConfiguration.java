package org.jobsite.partnerintegration.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-08 (Foundations §3.6). */
@Configuration(proxyBeanMethods = false)
@Import({PartnerController.class, PartnerProblemAdvice.class})
public class PartnerIntegrationApiConfiguration {}
