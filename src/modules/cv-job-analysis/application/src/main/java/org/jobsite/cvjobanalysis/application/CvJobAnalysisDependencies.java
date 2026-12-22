package org.jobsite.cvjobanalysis.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.cvjobanalysis.domain.port.AnalysisSettingsStore;
import org.jobsite.cvjobanalysis.domain.port.JobPostingReader;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;
import org.jobsite.cvjobanalysis.domain.port.SeekerLock;
import org.jobsite.cvjobanalysis.domain.port.SeekerProfileReader;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.cvjobanalysis.domain.port.TextExtractor;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.service.TextSimilarity;

/** Everything the BC-09 application layer needs (Foundations 5.6, seam TS-1). */
public record CvJobAnalysisDependencies(
    ParsedResumeRepository parsedResumes,
    SeekerAnalysisRepository seekerAnalyses,
    JobAnalysisRepository jobAnalyses,
    ReNormalizationTaskRepository reNormalizationTasks,
    PurgedSeekerRepository purgedSeekers,
    SeekerLock seekerLock,
    AnalysisSettingsStore settings,
    TextExtractor textExtractor,
    Translator translator,
    LanguageModel languageModel,
    TaxonomyReader taxonomy,
    SeekerProfileReader seekerProfiles,
    JobPostingReader jobPostings,
    TextSimilarity similarity,
    CvJobAnalysisSettings moduleSettings,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {

  public CvJobAnalysisDependencies {
    Objects.requireNonNull(parsedResumes, "parsedResumes");
    Objects.requireNonNull(seekerAnalyses, "seekerAnalyses");
    Objects.requireNonNull(jobAnalyses, "jobAnalyses");
    Objects.requireNonNull(reNormalizationTasks, "reNormalizationTasks");
    Objects.requireNonNull(purgedSeekers, "purgedSeekers");
    Objects.requireNonNull(seekerLock, "seekerLock");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(textExtractor, "textExtractor");
    Objects.requireNonNull(translator, "translator");
    Objects.requireNonNull(languageModel, "languageModel");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(seekerProfiles, "seekerProfiles");
    Objects.requireNonNull(jobPostings, "jobPostings");
    Objects.requireNonNull(similarity, "similarity");
    Objects.requireNonNull(moduleSettings, "moduleSettings");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
  }
}
