package org.jobsite.archfixture.kernel.testing;

import javax.sql.DataSource;
import org.springframework.context.annotation.Configuration;

/** Legal (questions.md §J Q-8): buildingblocks.testing is exempt from R6 and R11. */
@Configuration(proxyBeanMethods = false)
public class FixtureTestConfiguration {
  DataSource dataSource;
}
