package org.jobsite.cvjobanalysis.domain.service;

import java.text.Normalizer;
import java.util.Locale;

/** Pure text similarity 0..100 on canonicalized strings (Levenshtein based). */
public final class TextSimilarity {

  /**
   * trim, lower-case, collapse whitespace, drop Arabic diacritics and tatweel, unify alef forms.
   */
  public static String canonical(String s) {
    if (s == null) {
      return "";
    }
    String t = Normalizer.normalize(s, Normalizer.Form.NFKC);
    t = t.replaceAll("[\\u064B-\\u065F\\u0670\\u0640]", "");
    t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا');
    return t.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
  }

  /** {@code round(100 * (1 - lev / max(len)))} of the canonical forms; both empty gives 0. */
  public int similarity(String a, String b) {
    String ca = canonical(a);
    String cb = canonical(b);
    int max = Math.max(ca.length(), cb.length());
    if (max == 0) {
      return 0;
    }
    int lev = levenshtein(ca, cb);
    return (int) Math.round(100.0 * (1.0 - (double) lev / max));
  }

  private static int levenshtein(String a, String b) {
    int[] prev = new int[b.length() + 1];
    int[] cur = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) {
      prev[j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      cur[0] = i;
      for (int j = 1; j <= b.length(); j++) {
        int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
      }
      int[] tmp = prev;
      prev = cur;
      cur = tmp;
    }
    return prev[b.length()];
  }
}
