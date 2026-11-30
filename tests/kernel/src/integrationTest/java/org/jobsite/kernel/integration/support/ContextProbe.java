package org.jobsite.kernel.integration.support;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.application.MessageContext;

/** What fixture handlers observed: MessageContext, nested-call results and caught exceptions. */
public final class ContextProbe {

  private final Map<String, MessageContext> contexts = new ConcurrentHashMap<>();
  private final Map<String, Object> results = new ConcurrentHashMap<>();
  private final Map<String, Throwable> thrown = new ConcurrentHashMap<>();

  void context(String key, MessageContext context) {
    contexts.put(key, context);
  }

  void result(String key, Object result) {
    results.put(key, result);
  }

  void thrown(String key, Throwable t) {
    thrown.put(key, t);
  }

  public Optional<MessageContext> context(String key) {
    return Optional.ofNullable(contexts.get(key));
  }

  public Optional<Object> result(String key) {
    return Optional.ofNullable(results.get(key));
  }

  public Optional<Throwable> thrown(String key) {
    return Optional.ofNullable(thrown.get(key));
  }
}
