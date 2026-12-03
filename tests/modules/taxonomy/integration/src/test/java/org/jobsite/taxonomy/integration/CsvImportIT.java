package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

/** Slice S8 — CSV import/export over REST (§12; BC02-Q04 format; INV-12; AC-08, 09, 17). */
class CsvImportIT extends TaxonomyIntegrationTest {

  private static final String SKILL_HEADER =
      "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref";
  private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

  @Autowired ObjectMapper objectMapper;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private static byte[] withBom(String csv) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(BOM);
    out.write(csv.getBytes(StandardCharsets.UTF_8));
    return out.toByteArray();
  }

  private MockHttpServletResponse importCsv(byte[] content, String itemType, String listKey)
      throws Exception {
    var request =
        multipart("/api/v1/taxonomy-imports")
            .file(new MockMultipartFile("file", "import.csv", "text/csv", content))
            .param("itemType", itemType)
            .header(STUB_HEADER, ADMIN_HEADER);
    if (listKey != null) {
      request.param("listKey", listKey);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  private JsonNode body(MockHttpServletResponse response) throws Exception {
    return objectMapper.readTree(response.getContentAsByteArray());
  }

  @Test
  @DisplayName(
      "T-BC02-I08 AC-BC02-08 POST /taxonomy-imports with a UTF-8 BOM CSV and Arabic labels answers 201 and stores the exact Arabic text")
  void importWithBomAndArabic() throws Exception {
    String csv =
        SKILL_HEADER
            + "\nI08-WELD,لحام,Welding,HARD,لحام كهربائي|لحام بالقوس,arc welding,"
            + "\nI08-PM,إدارة المشاريع,Project management,SOFT,,,"
            + "http://data.europa.eu/esco/skill/pm\n";

    MockHttpServletResponse response = importCsv(withBom(csv), "SKILL", null);

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
    assertThat(body(response).path("proposed").asInt()).isEqualTo(2);
    assertThat(administration.currentChangeSet().value().proposals())
        .extracting(ProposedChangeView::code)
        .containsExactlyInAnyOrder("I08-WELD", "I08-PM");
    assertThat(
            jdbc.sql("SELECT data::text FROM taxonomy.proposed_change WHERE item_code = 'I08-PM'")
                .query(String.class)
                .single())
        .contains("إدارة المشاريع");

    givenPublished();
    SkillView weld = reader.findSkill(new SkillCode("I08-WELD")).orElseThrow();
    assertThat(weld.labelAr()).isEqualTo("لحام");
    assertThat(weld.synonyms())
        .containsExactlyInAnyOrder(ar("لحام كهربائي"), ar("لحام بالقوس"), en("arc welding"));
    assertThat(reader.findSkill(new SkillCode("I08-PM")).orElseThrow().labelAr())
        .isEqualTo("إدارة المشاريع");
  }

  @Test
  @DisplayName(
      "AC-BC02-08 INV-BC02-12 Q-BC02-T01 an invalid CSV is a full reject: 400 TAXONOMY_CSV_INVALID with every row error in the module-local problem extension rowErrors[], nothing proposed")
  void invalidCsvListsRowErrors() throws Exception {
    String csv =
        SKILL_HEADER
            + "\nI08-OK,لحام,Welding,HARD,,,"
            + "\nI08-BAD1,,No Arabic label,HARD,,,"
            + "\nI08-BAD2,نجارة,,HARD,,,\n";

    MockHttpServletResponse response =
        importCsv(csv.getBytes(StandardCharsets.UTF_8), "SKILL", null);

    assertThat(response.getStatus()).isEqualTo(400);
    assertThat(response.getContentType()).startsWith("application/problem+json");
    JsonNode problem = body(response);
    assertThat(problem.path("code").asText()).isEqualTo("TAXONOMY_CSV_INVALID");
    assertThat(problem.path("rowErrors").isArray()).isTrue();
    List<String> codes = new ArrayList<>();
    problem
        .path("rowErrors")
        .forEach(e -> {
          assertThat(e.path("row").asInt()).isPositive();
          assertThat(e.path("errorCode").asText()).isNotBlank();
          codes.add(e.path("code").asText());
        });
    assertThat(codes).containsExactlyInAnyOrder("I08-BAD1", "I08-BAD2");
    assertThat(count("SELECT count(*) FROM taxonomy.proposed_change")).isZero();
  }

  @Test
  @DisplayName(
      "AC-BC02-08 a CSV larger than 5 MB (under the 10,000-row limit) answers 413 TAXONOMY_CSV_TOO_LARGE")
  void tooManyBytes() throws Exception {
    String ref = "https://data.europa.eu/esco/skill/" + "x".repeat(450);
    String label = "y".repeat(190);
    String csv =
        IntStream.rangeClosed(1, 6_500)
            .mapToObj(i -> "I08-B" + i + ",ا" + label + ",E" + label + ",HARD,,," + ref)
            .collect(Collectors.joining("\n", SKILL_HEADER + "\n", "\n"));
    byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
    assertThat(bytes.length).isBetween(5 * 1024 * 1024 + 1, 8 * 1024 * 1024 - 1);

    MockHttpServletResponse response = importCsv(bytes, "SKILL", null);

    assertThat(response.getStatus()).isEqualTo(413);
    assertThat(body(response).path("code").asText()).isEqualTo("TAXONOMY_CSV_TOO_LARGE");
    assertThat(count("SELECT count(*) FROM taxonomy.proposed_change")).isZero();
  }

  @Test
  @DisplayName("AC-BC02-08 a CSV with more than 10,000 rows answers 413 TAXONOMY_CSV_TOO_LARGE")
  void tooManyRows() throws Exception {
    String csv =
        IntStream.rangeClosed(1, 10_001)
            .mapToObj(i -> "I08-" + i + ",م" + i + ",S" + i + ",HARD,,,")
            .collect(Collectors.joining("\n", SKILL_HEADER + "\n", "\n"));

    MockHttpServletResponse response =
        importCsv(csv.getBytes(StandardCharsets.UTF_8), "SKILL", null);

    assertThat(response.getStatus()).isEqualTo(413);
    assertThat(body(response).path("code").asText()).isEqualTo("TAXONOMY_CSV_TOO_LARGE");
    assertThat(count("SELECT count(*) FROM taxonomy.proposed_change")).isZero();
  }

  @Test
  @DisplayName(
      "T-BC02-A12 AC-BC02-17 LOCALITY items imported over REST and published are flat ACTIVE reference items")
  void importLocalities() throws Exception {
    String csv =
        "code,label_ar,label_en,order\n"
            + "I08-LOC-1,رفيديا,Rafidia,1\n"
            + "I08-LOC-2,الرمال,Al-Rimal,2\n";

    MockHttpServletResponse response =
        importCsv(csv.getBytes(StandardCharsets.UTF_8), "REFERENCE_ITEM", "LOCALITY");
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
    givenPublished();

    assertThat(reader.referenceList(ReferenceListKey.LOCALITY, false).orElseThrow().items())
        .extracting(ReferenceItemView::code)
        .containsExactlyInAnyOrder("I08-LOC-1", "I08-LOC-2");
  }

  @Test
  @DisplayName(
      "AC-BC02-09 GET /taxonomy-exports?itemType=SKILL answers text/csv in the import format plus status,replaced_by")
  void exportCsv() throws Exception {
    givenProposedSkill("I08-EXP", "لحام", "Welding", en("arc welding"));
    givenPublished();

    MockHttpServletResponse response =
        mvc.perform(
                get("/api/v1/taxonomy-exports")
                    .param("itemType", "SKILL")
                    .header(STUB_HEADER, ADMIN_HEADER))
            .andReturn()
            .getResponse();

    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getContentType()).startsWith("text/csv");
    String text = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
    if (text.startsWith("﻿")) {
      text = text.substring(1);
    }
    List<String> lines = text.lines().filter(l -> !l.isBlank()).toList();
    assertThat(lines.get(0)).isEqualTo(SKILL_HEADER + ",status,replaced_by");
    assertThat(lines).anySatisfy(l -> assertThat(l).startsWith("I08-EXP,لحام,Welding,HARD,"));
  }
}
