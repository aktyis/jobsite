package org.jobsite.cvjobanalysis.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.cvjobanalysis.domain.port.AnalysisSettingsStore;
import org.jobsite.cvjobanalysis.domain.port.JobPostingReader;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;
import org.jobsite.cvjobanalysis.domain.port.SeekerLock;
import org.jobsite.cvjobanalysis.domain.port.SeekerProfileReader;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.cvjobanalysis.domain.port.TextExtractor;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.service.TextSimilarity;

/** What the command handlers of BC-09 need (the module wires it from its dependencies). */
public record CommandDependencies(
    ParsedResumeRepository parsedResumes,
    SeekerAnalysisRepository seekerAnalyses,
    JobAnalysisRepository jobAnalyses,
    ReNormalizationTaskRepository tasks,
    PurgedSeekerRepository purged,
    SeekerLock seekerLock,
    AnalysisSettingsStore settings,
    TextExtractor textExtractor,
    LanguageModel languageModel,
    TaxonomyReader taxonomy,
    SeekerProfileReader seekerProfiles,
    JobPostingReader jobPostings,
    TextSimilarity similarity,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {}
