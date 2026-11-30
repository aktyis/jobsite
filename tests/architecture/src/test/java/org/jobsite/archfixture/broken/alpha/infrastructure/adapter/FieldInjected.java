package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

/** R20: field and setter injection. */
public class FieldInjected {
  @Autowired AlphaAdapter adapter;

  @Value("${x}")
  String x;

  @Autowired
  void setAdapter(AlphaAdapter adapter) {
    this.adapter = adapter;
  }
}
