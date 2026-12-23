package org.jobsite.jobdiscovery.api;

import org.jobsite.buildingblocks.application.CommandBus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Web layer of BC-12 (Foundations §3.6). */
@Configuration(proxyBeanMethods = false)
@Import({
  JobListingController.class,
  HomepageController.class,
  FilterValuesController.class,
  InterestedListController.class,
  SavedSearchController.class
})
public class JobDiscoveryApiConfiguration {

  @Bean
  ActivityEmitter jobDiscoveryActivityEmitter(CommandBus commands) {
    return new ActivityEmitter(commands);
  }
}
