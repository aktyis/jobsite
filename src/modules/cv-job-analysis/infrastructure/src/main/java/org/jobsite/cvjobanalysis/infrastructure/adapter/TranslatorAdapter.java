package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.springframework.beans.factory.ObjectProvider;

/** BC-03 as the {@link Translator} port (resolved at call time). */
public final class TranslatorAdapter implements Translator {

  private static final System.Logger LOG = System.getLogger(TranslatorAdapter.class.getName());

  private final ObjectProvider<org.jobsite.documentlanguage.contracts.api.Translator> upstream;

  public TranslatorAdapter(
      ObjectProvider<org.jobsite.documentlanguage.contracts.api.Translator> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<String> translate(String text, Language from, Language to) {
    Result<TranslatedTextView> r;
    try {
      r = upstream.getObject().translate(text, from, to);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "translation failed: " + e.getClass().getName());
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
    return r.map(TranslatedTextView::text);
  }
}
