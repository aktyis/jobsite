package org.jobsite.employer.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-05 (Foundations §3.6). */
@Configuration(proxyBeanMethods = false)
@Import({EmployerController.class, EmployerProblemAdvice.class})
public class EmployerApiConfiguration {}
