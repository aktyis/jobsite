package org.jobsite.content.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review S-7: entries without their required keys are skipped, not served. */
@Tag("BC-06")
class StrapiRequiredFieldsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String PUB = "'publishedAt':'2026-12-01T00:00:00Z'";

  private static JsonNode json(String s) throws Exception {
    return JSON.readTree(s.replace('\'', '"'));
  }

  @Test
  void newsAndHelpNeedSlugAndTitle() throws Exception {
    assertThat(
            StrapiMapper.news(
                json("{'id':1,'attributes':{'locale':'en','kind':'NEWS','title':'T'}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.news(
                json("{'id':1,'attributes':{'locale':'en','kind':'NEWS','slug':'s','title':' '}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.news(
                json("{'id':1,'attributes':{'locale':'en','kind':'NEWS','slug':'s','title':'T'}}")))
        .isPresent();
    assertThat(
            StrapiMapper.help(
                json("{'id':1,'attributes':{'locale':'en','kind':'FAQ','title':'T'}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.help(
                json("{'id':1,'attributes':{'locale':'en','kind':'FAQ','slug':'s'}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.help(
                json("{'id':1,'attributes':{'locale':'en','kind':'FAQ','slug':'s','title':'T'}}")))
        .isPresent();
  }

  @Test
  void toursContextHelpAndPolicyPagesNeedTheirKeys() throws Exception {
    assertThat(
            StrapiMapper.tour(
                json("{'id':1,'attributes':{'locale':'en','role':'ALL'," + PUB + "}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.tour(
                json(
                    "{'id':1,'attributes':{'locale':'en','role':'ALL','tourKey':'k',"
                        + PUB
                        + "}}")))
        .isPresent();
    assertThat(
            StrapiMapper.contextHelp(
                json("{'id':1,'attributes':{'locale':'en','title':'T'," + PUB + "}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.contextHelp(
                json("{'id':1,'attributes':{'locale':'en','pageKey':'p'," + PUB + "}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.contextHelp(
                json(
                    "{'id':1,'attributes':{'locale':'en','pageKey':'p','title':'T'," + PUB + "}}")))
        .isPresent();
    assertThat(
            StrapiMapper.policyPage(
                json("{'id':1,'attributes':{'locale':'en','key':'PRIVACY_POLICY'," + PUB + "}}")))
        .isEmpty();
    assertThat(
            StrapiMapper.policyPage(
                json(
                    "{'id':1,'attributes':{'locale':'en','key':'PRIVACY_POLICY','title':'T',"
                        + PUB
                        + "}}")))
        .isPresent();
  }
}
