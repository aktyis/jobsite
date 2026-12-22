package org.jobsite.cvjobanalysis.application;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Recording stubs of the ports, built with proxies: answers by method name, defaults otherwise. */
public final class Stubs {

  private Stubs() {}

  /** A stub plus the names of the calls it received, in order. */
  public static final class Stub<T> {
    public final T proxy;
    public final List<String> calls = new ArrayList<>();
    final Map<String, Function<Object[], Object>> answers = new HashMap<>();

    @SuppressWarnings("unchecked")
    Stub(Class<T> type) {
      InvocationHandler h =
          (p, m, args) -> {
            if (m.getDeclaringClass() == Object.class) {
              return switch (m.getName()) {
                case "hashCode" -> System.identityHashCode(p);
                case "equals" -> p == args[0];
                default -> "stub";
              };
            }
            calls.add(m.getName());
            Function<Object[], Object> f = answers.get(m.getName());
            if (f != null) {
              return f.apply(args == null ? new Object[0] : args);
            }
            if (m.isDefault()) {
              return InvocationHandler.invokeDefault(p, m, args);
            }
            Class<?> r = m.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class) return 0;
            if (r == long.class) return 0L;
            if (r == java.util.Optional.class) return java.util.Optional.empty();
            if (r == List.class) return List.of();
            return null;
          };
      this.proxy = (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, h);
    }

    public Stub<T> answer(String method, Function<Object[], Object> f) {
      answers.put(method, f);
      return this;
    }

    public long count(String method) {
      return calls.stream().filter(method::equals).count();
    }
  }

  public static <T> Stub<T> of(Class<T> type) {
    return new Stub<>(type);
  }
}
