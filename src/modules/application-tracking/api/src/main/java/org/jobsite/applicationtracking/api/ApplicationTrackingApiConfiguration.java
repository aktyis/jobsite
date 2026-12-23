package org.jobsite.applicationtracking.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-13 (Foundations section 3.6). */
@Configuration(proxyBeanMethods = false)
@Import({SeekerApplicationController.class, EmployerApplicationController.class})
public class ApplicationTrackingApiConfiguration {}
