package org.jobsite.kernel.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.contracts.Page;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Foundations §5.4: Page (K-32). */
@Tag("KERNEL")
class PageTest {

  @Test
  @DisplayName(
      "T-KRN-107 K-32 Page rejects page < 0, size < 1 and totalItems < 0 with IllegalArgumentException")
  void rejectsInvalidNumbers() {
    assertThatThrownBy(() -> new Page<>(List.of(), -1, 20, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Page<>(List.of(), 0, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Page<>(List.of(), 0, 20, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-108 K-32 Page rejects null items")
  void rejectsNullItems() {
    assertThatThrownBy(() -> new Page<String>(null, 0, 20, 0))
        .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-109 K-32 items is an unmodifiable copy")
  void itemsUnmodifiableCopy() {
    List<String> source = new ArrayList<>(List.of("a", "b"));
    Page<String> page = new Page<>(source, 0, 20, 2);

    source.add("c");

    assertThat(page.items()).containsExactly("a", "b");
    assertThatThrownBy(() -> page.items().add("d"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(page.page()).isZero();
    assertThat(page.size()).isEqualTo(20);
    assertThat(page.totalItems()).isEqualTo(2L);
  }

  @Test
  @DisplayName("T-KRN-110 K-32 empty(p, s) has no items and totalItems = 0")
  void empty() {
    Page<String> page = Page.empty(3, 50);

    assertThat(page.items()).isEmpty();
    assertThat(page.totalItems()).isZero();
    assertThat(page.page()).isEqualTo(3);
    assertThat(page.size()).isEqualTo(50);
  }

  @Test
  @DisplayName("T-KRN-111 K-32 empty(p, s) applies the same page and size rules")
  void emptyValidates() {
    assertThatThrownBy(() -> Page.empty(-1, 20)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Page.empty(0, 0)).isInstanceOf(IllegalArgumentException.class);
  }
}
