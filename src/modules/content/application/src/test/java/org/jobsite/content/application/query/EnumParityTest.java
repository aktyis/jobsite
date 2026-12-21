package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Arch review S-4: contract and domain enums must not drift (they are mapped by name). */
@Tag("BC-06")
class EnumParityTest {

  @Test
  void articleKindsMatch() {
    assertThat(names(ArticleKind.values()))
        .containsExactly(names(org.jobsite.content.domain.model.ArticleKind.values()));
    for (ArticleKind k : ArticleKind.values()) {
      assertThat(ContentViews.contract(ContentViews.domain(k))).isEqualTo(k);
    }
    assertThat(ContentViews.domain((ArticleKind) null)).isNull();
    assertThat(ContentViews.contract((org.jobsite.content.domain.model.ArticleKind) null)).isNull();
  }

  @Test
  void audienceRolesMatch() {
    assertThat(names(AudienceRole.values()))
        .containsExactly(names(org.jobsite.content.domain.model.AudienceRole.values()));
    for (AudienceRole r : AudienceRole.values()) {
      assertThat(ContentViews.contract(ContentViews.domain(r))).isEqualTo(r);
    }
    assertThat(ContentViews.domain((AudienceRole) null)).isNull();
    assertThat(ContentViews.contract((org.jobsite.content.domain.model.AudienceRole) null))
        .isNull();
  }

  private static String[] names(Enum<?>[] values) {
    return Arrays.stream(values).map(Enum::name).toArray(String[]::new);
  }
}
