package org.jobsite.cvjobanalysis.application.query;

import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.jobsite.cvjobanalysis.domain.service.TextSimilarity;

/** What the query handlers of BC-09 need. */
public record QueryDependencies(
    ParsedResumeRepository parsedResumes,
    SeekerAnalysisRepository seekerAnalyses,
    JobAnalysisRepository jobAnalyses,
    TaxonomyReader taxonomy,
    Translator translator,
    TextSimilarity similarity) {}
