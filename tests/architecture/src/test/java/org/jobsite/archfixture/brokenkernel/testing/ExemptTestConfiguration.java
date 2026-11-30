package org.jobsite.archfixture.brokenkernel.testing;

import javax.sql.DataSource;
import org.springframework.context.annotation.Configuration;

/** Exempt (§J Q-8): must NOT be reported by R6/R11 in the broken-kernel scope. */
@Configuration(proxyBeanMethods = false)
public class ExemptTestConfiguration {
  DataSource dataSource;
}
