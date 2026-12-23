package org.jobsite.notification.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-15 (Foundations section 3.6). */
@Configuration(proxyBeanMethods = false)
@Import({
  InAppNotificationController.class,
  NotificationStreamController.class,
  NotificationPreferenceController.class,
  NotificationAdminController.class
})
public class NotificationApiConfiguration {}
