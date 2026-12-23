package org.jobsite.archfixture.broken.alpha.application.testing;

import javax.sql.DataSource;
import org.springframework.context.annotation.Configuration;

/** R6/R11: a module package named testing is NOT exempt (§J Q-8 exactness). */
@Configuration(proxyBeanMethods = false)
public class ModuleTestingLookAlike {
  DataSource dataSource;
}
