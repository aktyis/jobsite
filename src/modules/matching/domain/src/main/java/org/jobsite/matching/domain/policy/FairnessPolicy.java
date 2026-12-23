package org.jobsite.matching.domain.policy;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Structural fairness check: no scoring input type carries a protected attribute (gender, INV-19,
 * INV-20). Walks record components and fields recursively, including generic arguments.
 */
public final class FairnessPolicy {

  private static final Set<String> PROTECTED = Set.of("gender", "sex");

  private FairnessPolicy() {}

  /** Throws {@link IllegalStateException} naming the first protected attribute found. */
  public static void assertNoProtectedAttributes(Class<?> scoringInputType) {
    walk(scoringInputType, new HashSet<>());
  }

  private static void walk(Type type, Set<Class<?>> seen) {
    if (type instanceof ParameterizedType p) {
      for (Type argument : p.getActualTypeArguments()) {
        walk(argument, seen);
      }
      walk(p.getRawType(), seen);
      return;
    }
    if (!(type instanceof Class<?> c) || c.isPrimitive() || c.isArray() || !seen.add(c)) {
      return;
    }
    if (c.getName().startsWith("java.")) {
      return;
    }
    if (isProtected(c.getSimpleName())) {
      throw new IllegalStateException("protected attribute type " + c.getName());
    }
    if (c.isRecord()) {
      for (RecordComponent rc : c.getRecordComponents()) {
        check(c, rc.getName());
        walk(rc.getGenericType(), seen);
      }
    }
    for (Field f : c.getDeclaredFields()) {
      if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) {
        continue;
      }
      check(c, f.getName());
      walk(f.getGenericType(), seen);
    }
  }

  private static void check(Class<?> owner, String name) {
    if (isProtected(name)) {
      throw new IllegalStateException("protected attribute " + owner.getName() + "." + name);
    }
  }

  private static boolean isProtected(String name) {
    String lower = name.toLowerCase(Locale.ROOT);
    return PROTECTED.stream().anyMatch(lower::contains);
  }
}
