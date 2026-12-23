package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;

/** Parsing and creation shared by the typed IDs of this package (K-10). */
final class TypedIds {

  /** Canonical 8-4-4-4-12 hex form; {@link UUID#fromString} alone also accepts short groups. */
  private static final Pattern UUID_TEXT =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  private TypedIds() {}

  /** {@code of(String)}: success for a canonical UUID string, else {@code COMMON_INVALID_ID}. */
  static <T> Result<T> parse(String text, String typeName, Function<UUID, T> constructor) {
    if (text == null || !UUID_TEXT.matcher(text).matches()) {
      return Result.failure(
          Error.validation(CommonErrors.INVALID_ID, typeName + " must be a UUID."));
    }
    return Result.success(constructor.apply(UUID.fromString(text)));
  }

  /** {@code newId(IdGenerator)}: the next UUID of the generator. */
  static UUID next(IdGenerator ids) {
    return Objects.requireNonNull(Objects.requireNonNull(ids, "ids").newUuid(), "generated UUID");
  }
}
