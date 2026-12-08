package org.jobsite.identityaccess.api;

import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** REST controllers of BC-01 (Foundations §3.1 fixed class; package §12). */
@Configuration(proxyBeanMethods = false)
@Import({
  SessionController.class,
  AccountActivationController.class,
  EmailVerificationController.class,
  PasswordController.class,
  CurrentUserController.class,
  AdminAccessLogController.class,
  AdminRoleController.class,
  AdminStaffAccountController.class
})
public class IdentityAccessApiConfiguration {

  @Bean
  IdentityAccessHttp identityAccessHttp(ProblemFactory problems, CurrentUser currentUser) {
    return new IdentityAccessHttp(problems, currentUser);
  }

  /**
   * Before the security filter chain (order -100), so 403s the chain writes itself are seen too
   * (S3, Q-BC01-P04); the caller is captured when the 403 is set.
   */
  @Bean
  FilterRegistrationBean<AccessDeniedLogger> identityAccessDeniedLogger(
      CommandBus commands, CurrentUser currentUser) {
    FilterRegistrationBean<AccessDeniedLogger> registration =
        new FilterRegistrationBean<>(new AccessDeniedLogger(commands, currentUser));
    registration.setOrder(SecurityProperties.DEFAULT_FILTER_ORDER - 1);
    registration.addUrlPatterns("/*");
    return registration;
  }
}
