package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.port.ExtractedText;
import org.jobsite.cvjobanalysis.domain.port.TextExtractor;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-03 as the {@link TextExtractor} port. The BC-03 bean is resolved at call time, never in the
 * constructor (host bean-cycle risk).
 */
public final class TextExtractorAdapter implements TextExtractor {

  private static final System.Logger LOG = System.getLogger(TextExtractorAdapter.class.getName());

  private final ObjectProvider<org.jobsite.documentlanguage.contracts.api.TextExtractor> upstream;

  public TextExtractorAdapter(
      ObjectProvider<org.jobsite.documentlanguage.contracts.api.TextExtractor> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<ExtractedText> extract(DocumentId documentId) {
    Result<ExtractedTextView> r;
    try {
      r = upstream.getObject().extract(documentId);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "text extraction failed: " + e.getClass().getName());
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
    return r.map(v -> new ExtractedText(v.text() == null ? "" : v.text(), null));
  }
}
