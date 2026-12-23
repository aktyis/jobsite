package org.jobsite.applicationtracking.infrastructure.adapter;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/** A one-bean {@link ObjectProvider} for adapter tests. */
final class Beans {

  private Beans() {}

  static <T> ObjectProvider<T> provider(Class<T> type, T bean) {
    DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
    factory.registerSingleton("bean", bean);
    return factory.getBeanProvider(type);
  }
}
