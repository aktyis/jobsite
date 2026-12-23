package org.jobsite.backoffice.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-14 (Foundations section 3.6). */
@Configuration(proxyBeanMethods = false)
@Import({
  VerificationController.class,
  AccountController.class,
  AuditController.class,
  SettingController.class,
  ModerationController.class,
  PolicyPartnerController.class,
  ReportController.class,
  BackOfficeProblemAdvice.class
})
public class BackOfficeApiConfiguration {}
