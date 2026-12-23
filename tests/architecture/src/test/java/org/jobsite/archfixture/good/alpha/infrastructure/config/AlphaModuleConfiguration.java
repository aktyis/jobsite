package org.jobsite.archfixture.good.alpha.infrastructure.config;

import java.time.Clock;
import org.jobsite.archfixture.good.alpha.application.command.RegisterAlphaHandler;
import org.jobsite.archfixture.good.alpha.domain.repository.AlphaRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AlphaModuleConfiguration {
  @Bean
  RegisterAlphaHandler registerAlphaHandler(AlphaRepository alphas, Clock clock) {
    return new RegisterAlphaHandler(alphas, clock);
  }
}
