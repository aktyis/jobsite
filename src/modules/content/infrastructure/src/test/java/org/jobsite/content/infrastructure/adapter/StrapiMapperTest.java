package org.jobsite.content.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** P3-BC06-T-REF: the ContentRef is the smallest id across an entry and its localizations. */
@Tag("BC-06")
class StrapiMapperTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode json(String s) throws Exception {
    return JSON.readTree(s.replace('\'', '"'));
  }

  @Test
  void localizationWithSmallerIdWins() throws Exception {
    JsonNode en =
        json(
            "{'id':7,'attributes':{'locale':'en','localizations':{'data':"
                + "[{'id':3,'attributes':{'locale':'ar'}}]}}}");
    assertThat(StrapiMapper.canonicalRef(en).value()).isEqualTo("3");
  }

  @Test
  void ownIdWinsWhenSmallest() throws Exception {
    JsonNode ar =
        json(
            "{'id':2,'attributes':{'locale':'ar','localizations':{'data':"
                + "[{'id':9,'attributes':{'locale':'en'}},{'id':5,'attributes':{'locale':'en'}}]}}}");
    assertThat(StrapiMapper.canonicalRef(ar).value()).isEqualTo("2");
  }

  @Test
  void bothLanguageVersionsGetTheSameRef() throws Exception {
    JsonNode ar =
        json("{'id':12,'attributes':{'locale':'ar','localizations':[{'id':11,'locale':'en'}]}}");
    JsonNode en =
        json("{'id':11,'attributes':{'locale':'en','localizations':[{'id':12,'locale':'ar'}]}}");
    assertThat(StrapiMapper.canonicalRef(ar)).isEqualTo(StrapiMapper.canonicalRef(en));
    assertThat(StrapiMapper.canonicalRef(ar).value()).isEqualTo("11");
  }

  @Test
  void noLocalizationsMeansOwnIdAndInvalidIdsAreIgnored() throws Exception {
    assertThat(StrapiMapper.canonicalRef(json("{'id':42,'attributes':{'locale':'en'}}")).value())
        .isEqualTo("42");
    JsonNode odd =
        json(
            "{'id':8,'attributes':{'locale':'en','localizations':{'data':"
                + "[{'id':0},{'id':-4},{'attributes':{'locale':'ar'}}]}}}");
    assertThat(StrapiMapper.canonicalRef(odd).value()).isEqualTo("8");
  }

  @Test
  void newsMappingUsesCanonicalRefLanguagesAndDraftStatus() throws Exception {
    JsonNode entry =
        json(
            "{'id':7,'attributes':{'locale':'en','slug':'s','kind':'NEWS','title':'T',"
                + "'publishedAt':null,'updatedAt':'2026-12-01T00:00:00Z',"
                + "'localizations':{'data':[{'id':3,'attributes':{'locale':'ar'}}]}}}");
    NewsArticle n = StrapiMapper.news(entry).orElseThrow();
    assertThat(n.ref().value()).isEqualTo("3");
    assertThat(n.language()).isEqualTo(Language.EN);
    assertThat(n.availableLanguages()).containsExactlyInAnyOrder(Language.EN, Language.AR);
    assertThat(n.status()).isEqualTo(PublicationStatus.DRAFT);
  }

  @Test
  void featuredPickWithInvalidUuidIsSkipped() throws Exception {
    assertThat(StrapiMapper.pick(json("{'id':1,'attributes':{'jobPostingId':'not-a-uuid'}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.pick(
                json(
                    "{'id':1,'attributes':{'jobPostingId':'00000000-0000-4000-b000-00000000000a',"
                        + "'displayOrder':2,'publishedAt':'2026-12-01T00:00:00Z'}}")))
        .hasValueSatisfying(p -> {
          assertThat(p.displayOrder()).isEqualTo(2);
          assertThat(p.status()).isEqualTo(PublicationStatus.PUBLISHED);
        });
  }
}
