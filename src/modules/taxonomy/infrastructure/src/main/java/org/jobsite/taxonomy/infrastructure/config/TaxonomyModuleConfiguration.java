package org.jobsite.taxonomy.infrastructure.config;

import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring wiring of BC-02 (Foundations §3.1 fixed class, §5.8). Phase 1 step 1.4: only the {@link
 * ModuleDescriptor}, so the kernel migrates schema {@code taxonomy} (outbox, inbox, module
 * migrations) and polls its outbox/inbox. Handlers, adapters and repositories are added with the
 * BC-02 slices.
 */
@Configuration(proxyBeanMethods = false)
public class TaxonomyModuleConfiguration {

  @Bean
  ModuleDescriptor taxonomyModule() {
    return ModuleDescriptor.of(TaxonomyModule.ID);
  }
}
