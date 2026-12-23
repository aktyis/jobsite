package org.jobsite.backoffice.integration.support;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Registry of the fakes of the owner modules' {@code contracts.api} interfaces (slice plan rule 17,
 * as BC-13 rule 16). The fakes are {@link Proxy} instances, one per interface: every method records
 * its call, runs the script registered for {@code Interface.method} when there is one, and
 * otherwise answers a neutral default built from the generic return type ({@code Result<T>} is a
 * Success of a default T, {@code Optional} is empty, collections are empty, a {@link Page} is
 * empty, a record is built from default components). Instance state only: a test script is removed
 * by {@link #reset()}, which the base class calls before every test and which installs the defaults
 * of {@link #installDefaults()}.
 */
public final class ScriptedOwners {

  /** One recorded call. */
  public record Call(String owner, String method, List<Object> args) {}

  private final Map<String, Function<Object[], Object>> scripts = new ConcurrentHashMap<>();
  private final List<Call> calls = new CopyOnWriteArrayList<>();
  private final Map<Class<?>, Object> proxies = new ConcurrentHashMap<>();

  @SuppressWarnings("unchecked")
  public <T> T create(Class<T> type) {
    return (T)
        proxies.computeIfAbsent(
            type, t -> Proxy.newProxyInstance(t.getClassLoader(), new Class<?>[] {t}, handler(t)));
  }

  private InvocationHandler handler(Class<?> owner) {
    return (proxy, method, args) -> {
      if (method.getDeclaringClass() == Object.class) {
        return switch (method.getName()) {
          case "toString" -> "ScriptedOwner(" + owner.getSimpleName() + ")";
          case "hashCode" -> System.identityHashCode(proxy);
          default -> proxy == args[0];
        };
      }
      Object[] actual = args == null ? new Object[0] : args;
      calls.add(new Call(owner.getSimpleName(), method.getName(), java.util.Arrays.asList(actual)));
      Function<Object[], Object> script =
          scripts.get(owner.getSimpleName() + "." + method.getName());
      if (script != null) {
        return script.apply(actual);
      }
      return defaultOf(method.getGenericReturnType(), 0);
    };
  }

  /** Script for {@code Owner.method}; the function receives the call arguments. */
  public void on(Class<?> owner, String method, Function<Object[], Object> script) {
    scripts.put(owner.getSimpleName() + "." + method, script);
  }

  public List<Call> calls(Class<?> owner, String method) {
    return calls.stream()
        .filter(c -> c.owner().equals(owner.getSimpleName()) && c.method().equals(method))
        .toList();
  }

  public List<Call> allCalls() {
    return List.copyOf(calls);
  }

  public void reset() {
    scripts.clear();
    calls.clear();
    installDefaults();
  }

  /** The answers every test starts from: the versions the package cases use. */
  private void installDefaults() {
    on(
        org.jobsite.matching.contracts.api.MatchingPolicyAdminApi.class,
        "adjust",
        a -> Result.success(7));
    on(
        org.jobsite.matching.contracts.api.MatchingPolicyAdminApi.class,
        "rollBack",
        a -> Result.success(9));
    on(
        org.jobsite.taxonomy.contracts.api.TaxonomyAdministration.class,
        "publishRelease",
        a -> Result.success(new org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion(4)));
    on(
        org.jobsite.employer.contracts.api.EmployerVerificationReader.class,
        "findOpenCase",
        a ->
            Optional.of(
                defaultOf(org.jobsite.employer.contracts.api.VerificationCaseView.class, 0)));
    on(
        org.jobsite.employer.contracts.api.EmployerVerificationReader.class,
        "documentUrl",
        a -> Result.success(URI.create("https://files.example/doc?sig=IT-SIGNED-URL")));
  }

  // ------------------------------------------------------------------ default answers

  public static Object defaultOf(Type type, int depth) {
    if (type instanceof ParameterizedType p) {
      Class<?> raw = (Class<?>) p.getRawType();
      Type first = p.getActualTypeArguments().length > 0 ? p.getActualTypeArguments()[0] : null;
      if (raw == Result.class) {
        return Result.success(first == null ? null : defaultOf(first, depth + 1));
      }
      if (raw == Optional.class) {
        return Optional.empty();
      }
      if (raw == List.class) {
        return List.of();
      }
      if (raw == Set.class) {
        return Set.of();
      }
      if (raw == Map.class) {
        return Map.of();
      }
      if (raw == Page.class) {
        return new Page<>(List.of(), 0, 20, 0);
      }
      return null;
    }
    Class<?> c = (Class<?>) type;
    if (c == void.class || c == Void.class) {
      return null;
    }
    if (c == boolean.class || c == Boolean.class) {
      return false;
    }
    if (c == int.class || c == Integer.class) {
      return 1;
    }
    if (c == long.class || c == Long.class) {
      return 1L;
    }
    if (c == String.class) {
      return "x";
    }
    if (c == UUID.class) {
      return UUID.randomUUID();
    }
    if (c == URI.class) {
      return URI.create("https://files.example/doc?sig=IT-SIGNED-URL");
    }
    if (c == Instant.class) {
      return Instant.now();
    }
    if (c == LocalDate.class) {
      return LocalDate.now();
    }
    if (c == BigDecimal.class) {
      return BigDecimal.ONE;
    }
    if (c == List.class) {
      return List.of();
    }
    if (c == Set.class) {
      return Set.of();
    }
    if (c == Map.class) {
      return Map.of();
    }
    if (c.isEnum()) {
      return c.getEnumConstants()[0];
    }
    if (c.isRecord() && depth < 5) {
      RecordComponent[] components = c.getRecordComponents();
      Class<?>[] types = new Class<?>[components.length];
      List<Object> values = new ArrayList<>();
      for (int i = 0; i < components.length; i++) {
        types[i] = components[i].getType();
        values.add(defaultOf(components[i].getGenericType(), depth + 1));
      }
      try {
        return c.getDeclaredConstructor(types).newInstance(values.toArray());
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("no default for " + c.getName(), e);
      }
    }
    return null;
  }

  /** Reads a method by name for scripts that need the generic type of a parameter. */
  static Method find(Class<?> owner, String name) {
    for (Method m : owner.getMethods()) {
      if (m.getName().equals(name)) {
        return m;
      }
    }
    throw new IllegalArgumentException(owner + "." + name);
  }
}
