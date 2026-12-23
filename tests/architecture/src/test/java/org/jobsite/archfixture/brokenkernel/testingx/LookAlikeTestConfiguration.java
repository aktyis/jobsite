package org.jobsite.archfixture.brokenkernel.testingx;

import javax.sql.DataSource;
import org.springframework.context.annotation.Configuration;

/** R6/R11: look-alike package testingx is NOT exempt (§J Q-8 exactness). */
@Configuration(proxyBeanMethods = false)
public class LookAlikeTestConfiguration {
  DataSource dataSource;
}
