package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.time.Duration;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The {@link Translator} port: the BC-03 translator behind a time slice (G-XQ-31). Lives in the
 * adapter package because it names the BC-03 contract.
 */
@Configuration(proxyBeanMethods = false)
public class TranslatorBeans {

  @Bean(destroyMethod = "close")
  Translator cvJobAnalysisTranslator(
      ObjectProvider<org.jobsite.documentlanguage.contracts.api.Translator> upstream,
      @Value("${jobsite.cv-job-analysis.query.translator-timeout:#{null}}") Duration timeout) {
    return new TimeBoundedTranslator(
        new TranslatorAdapter(upstream),
        timeout == null ? TimeBoundedTranslator.DEFAULT_SLICE : timeout);
  }
}
