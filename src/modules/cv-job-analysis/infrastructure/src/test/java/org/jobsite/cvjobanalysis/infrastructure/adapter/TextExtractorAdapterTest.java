package org.jobsite.cvjobanalysis.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;
import org.junit.jupiter.api.Test;

class TextExtractorAdapterTest {

  private final DocumentId doc = new DocumentId(UUID.randomUUID());
  private final TextExtractor upstream = mock(TextExtractor.class);
  private final TextExtractorAdapter adapter =
      new TextExtractorAdapter(Beans.provider(TextExtractor.class, upstream));

  @Test
  void mapsTheText() {
    when(upstream.extract(doc))
        .thenReturn(Result.success(new ExtractedTextView(doc, "hello", null)));
    var r = adapter.extract(doc);
    assertThat(r.value().text()).isEqualTo("hello");
    assertThat(r.value().languageHint()).isNull();
  }

  @Test
  void passesFailuresThrough() {
    when(upstream.extract(doc)).thenReturn(Result.failure(Error.notFound("DOC_MISSING", "gone")));
    assertThat(adapter.extract(doc).error().code()).isEqualTo("DOC_MISSING");
  }

  @Test
  void aThrownErrorIsUnavailable() {
    when(upstream.extract(doc)).thenThrow(new IllegalStateException("boom"));
    assertThat(adapter.extract(doc).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
  }
}
