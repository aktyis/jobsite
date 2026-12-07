package org.jobsite.taxonomy.domain.model;

import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * The normalization rule of BC-02 §7 {@code TermNormalizer}: trim, collapse white space, lower
 * case; Arabic: strip diacritics (tashkeel) and tatweel, unify alef forms (أ إ آ → ا), ى → ي, ة →
 * ه. The Arabic folding is harmless for Latin text, so it is applied for both languages.
 */
public final class TermNormalization {

  private TermNormalization() {}

  /** The normalized form of {@code term}; {@code null} stays {@code null}. */
  public static String normalize(String term, Language language) {
    Objects.requireNonNull(language, "language");
    if (term == null) {
      return null;
    }
    StringBuilder out = new StringBuilder(term.length());
    boolean pendingSpace = false;
    for (int i = 0; i < term.length(); i++) {
      char c = term.charAt(i);
      if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
        pendingSpace = out.length() > 0;
        continue;
      }
      if (isArabicMark(c)) {
        continue;
      }
      if (pendingSpace) {
        out.append(' ');
        pendingSpace = false;
      }
      out.append(fold(c));
    }
    return out.toString().toLowerCase(Locale.ROOT);
  }

  private static boolean isArabicMark(char c) {
    return (c >= 'ً' && c <= 'ٟ') || c == 'ٰ' || c == 'ـ';
  }

  private static char fold(char c) {
    return switch (c) {
      case 'أ', 'إ', 'آ', 'ٱ' -> 'ا';
      case 'ى' -> 'ي';
      case 'ة' -> 'ه';
      default -> c;
    };
  }
}
