package org.jobsite.activitytracking.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-10 (Foundations §3.6). */
@Configuration(proxyBeanMethods = false)
@Import(ActivityTrackingController.class)
public class ActivityTrackingApiConfiguration {}
