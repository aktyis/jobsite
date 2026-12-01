package org.jobsite.buildingblocks.infrastructure.security;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Parser of the stub-mode header (Foundations §8.2): {@code X-Stub-User:
 * <userAccountId>;roles=JOB_SEEKER,EMPLOYER_OWNER;mfa=true;sid=<session>}. {@code roles}, {@code
 * mfa} and {@code sid} are optional; {@code mfa} defaults to {@code false}; {@code sid} is the
 * session reference given to {@link AuthenticatedRequestRefiner}.
 */
final class StubUserHeader {

  static final String NAME = "X-Stub-User";

  private static final Pattern UUID_TEXT =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  private StubUserHeader() {}

  /** The authentication, or empty if the header is malformed. */
  static Optional<ActorAuthentication> authenticate(String header) {
    return parse(header).map(a -> new ActorAuthentication(a, sessionOf(header)));
  }

  /** The actor, or empty if the header is malformed. */
  static Optional<Actor> parse(String header) {
    if (header == null || header.isBlank()) {
      return Optional.empty();
    }
    String[] parts = header.split(";", -1);
    String id = parts[0].strip();
    if (!UUID_TEXT.matcher(id).matches()) {
      return Optional.empty();
    }
    Set<Role> roles = EnumSet.noneOf(Role.class);
    boolean mfa = false;
    for (int i = 1; i < parts.length; i++) {
      String part = parts[i].strip();
      if (part.isEmpty()) {
        continue;
      }
      int eq = part.indexOf('=');
      if (eq < 0) {
        return Optional.empty();
      }
      String key = part.substring(0, eq).strip().toLowerCase(Locale.ROOT);
      String value = part.substring(eq + 1).strip();
      switch (key) {
        case "roles" -> {
          for (String role : value.split(",", -1)) {
            String name = role.strip().toUpperCase(Locale.ROOT);
            if (name.isEmpty()) {
              continue;
            }
            Optional<Role> parsed = role(name);
            if (parsed.isEmpty()) {
              return Optional.empty();
            }
            roles.add(parsed.get());
          }
        }
        case "sid" -> {
          if (value.isEmpty()) {
            return Optional.empty();
          }
        }
        case "mfa" -> {
          if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
            return Optional.empty();
          }
          mfa = Boolean.parseBoolean(value);
        }
        default -> {
          return Optional.empty();
        }
      }
    }
    return Optional.of(Actor.user(new UserAccountId(UUID.fromString(id)), roles, mfa));
  }

  private static String sessionOf(String header) {
    for (String part : header.split(";", -1)) {
      String p = part.strip();
      if (p.toLowerCase(Locale.ROOT).startsWith("sid=")) {
        return p.substring(4).strip();
      }
    }
    return null;
  }

  private static Optional<Role> role(String name) {
    for (Role r : Role.values()) {
      if (r.name().equals(name)) {
        return Optional.of(r);
      }
    }
    return Optional.empty();
  }
}
