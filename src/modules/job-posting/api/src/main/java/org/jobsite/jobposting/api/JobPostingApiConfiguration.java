package org.jobsite.jobposting.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-07 (Foundations §3.6). */
@Configuration(proxyBeanMethods = false)
@Import({JobPostingController.class, JobPostingProblemAdvice.class})
public class JobPostingApiConfiguration {}
