package org.jobsite.taxonomy.domain.model;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;

/**
 * Label factory (Q-BC02-P04): both labels trimmed, non-blank and at most 200 characters (column
 * size); the kernel's {@code COMMON_LOCALIZED_TEXT_INCOMPLETE} becomes {@code
 * TAXONOMY_LABEL_REQUIRED} (INV-BC02-02). Control characters (NUL, C0, C1) are rejected the same
 * way: PostgreSQL refuses NUL in {@code text}/{@code jsonb} (code review S6).
 */
public final class Labels {

  /** Maximum label length ({@code label_ar}, {@code label_en} are {@code varchar(200)}). */
  public static final int MAX_LENGTH = 200;

  private Labels() {}

  /** The bilingual label, or {@code TAXONOMY_LABEL_REQUIRED}. */
  public static Result<LocalizedText> of(String ar, String en) {
    String a = ar == null ? null : ar.strip();
    String e = en == null ? null : en.strip();
    if (tooLong(a) || tooLong(e) || TextRules.hasControl(a) || TextRules.hasControl(e)) {
      return Result.failure(TaxonomyErrors.labelRequired());
    }
    Result<LocalizedText> text = LocalizedText.of(a, e);
    return text.isSuccess() ? text : Result.failure(TaxonomyErrors.labelRequired());
  }

  private static boolean tooLong(String s) {
    return s != null && s.length() > MAX_LENGTH;
  }
}
