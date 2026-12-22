package org.jobsite.matching.application;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** Hand-made stubs for the ports: a dynamic proxy that logs every call and answers by function. */
public final class Stubs {

  /** One call of a stubbed port. */
  public record Call(String type, String method, List<Object> args) {
    public String name() {
      return type + "." + method;
    }
  }

  /** Marker: no answer given, use the default of the return type. */
  public static final Object DEFAULT = new Object();

  private Stubs() {}

  @SuppressWarnings("unchecked")
  public static <T> T of(Class<T> type, List<Call> log, Function<Call, Object> answer) {
    return (T)
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, args) -> {
              if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                  case "toString" -> type.getSimpleName() + " stub";
                  case "hashCode" -> System.identityHashCode(proxy);
                  default -> proxy == args[0];
                };
              }
              Call call =
                  new Call(
                      type.getSimpleName(),
                      method.getName(),
                      args == null ? List.of() : java.util.Arrays.asList(args));
              log.add(call);
              Object result = answer.apply(call);
              return result == DEFAULT ? defaultOf(method.getReturnType()) : result;
            });
  }

  public static <T> T of(Class<T> type, List<Call> log) {
    return of(type, log, c -> DEFAULT);
  }

  private static Object defaultOf(Class<?> type) {
    if (type == int.class) {
      return 0;
    }
    if (type == long.class) {
      return 0L;
    }
    if (type == boolean.class) {
      return false;
    }
    if (type == Optional.class) {
      return Optional.empty();
    }
    if (type == List.class) {
      return List.of();
    }
    if (type == Set.class) {
      return Set.of();
    }
    if (type == Map.class) {
      return Map.of();
    }
    return null;
  }
}
