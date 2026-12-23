package org.jobsite.content.application.query;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jobsite.content.domain.port.ContentReader;

/** A {@link ContentReader} answering only the methods a test stubs; records every call. */
public final class FakeReader {

  private final Map<String, Function<Object[], Object>> answers = new HashMap<>();
  public final List<String> calls = new ArrayList<>();

  public FakeReader on(String method, Function<Object[], Object> answer) {
    answers.put(method, answer);
    return this;
  }

  @SuppressWarnings("ReferenceEquality") // Object.equals of a proxy is identity
  public ContentReader reader() {
    return (ContentReader)
        Proxy.newProxyInstance(
            ContentReader.class.getClassLoader(),
            new Class<?>[] {ContentReader.class},
            (proxy, method, args) -> {
              if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> proxy == args[0];
                  default -> "FakeReader";
                };
              }
              calls.add(method.getName());
              Function<Object[], Object> answer = answers.get(method.getName());
              if (answer == null) {
                throw new UnsupportedOperationException(method.getName());
              }
              return answer.apply(args);
            });
  }
}
