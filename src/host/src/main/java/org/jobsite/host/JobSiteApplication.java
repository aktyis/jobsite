package org.jobsite.host;

import org.jobsite.activitytracking.api.ActivityTrackingApiConfiguration;
import org.jobsite.activitytracking.infrastructure.config.ActivityTrackingModuleConfiguration;
import org.jobsite.applicationtracking.api.ApplicationTrackingApiConfiguration;
import org.jobsite.applicationtracking.infrastructure.config.ApplicationTrackingModuleConfiguration;
import org.jobsite.backoffice.api.BackOfficeApiConfiguration;
import org.jobsite.backoffice.infrastructure.config.BackOfficeModuleConfiguration;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.content.api.ContentApiConfiguration;
import org.jobsite.content.infrastructure.config.ContentModuleConfiguration;
import org.jobsite.cvjobanalysis.infrastructure.config.CvJobAnalysisModuleConfiguration;
import org.jobsite.documentlanguage.api.DocumentLanguageApiConfiguration;
import org.jobsite.documentlanguage.infrastructure.config.DocumentLanguageModuleConfiguration;
import org.jobsite.employer.api.EmployerApiConfiguration;
import org.jobsite.employer.infrastructure.config.EmployerModuleConfiguration;
import org.jobsite.identityaccess.api.IdentityAccessApiConfiguration;
import org.jobsite.identityaccess.infrastructure.config.IdentityAccessModuleConfiguration;
import org.jobsite.jobdiscovery.api.JobDiscoveryApiConfiguration;
import org.jobsite.jobdiscovery.infrastructure.config.JobDiscoveryModuleConfiguration;
import org.jobsite.jobposting.api.JobPostingApiConfiguration;
import org.jobsite.jobposting.infrastructure.config.JobPostingModuleConfiguration;
import org.jobsite.jobseekerprofile.api.JobSeekerProfileApiConfiguration;
import org.jobsite.jobseekerprofile.infrastructure.config.JobSeekerProfileModuleConfiguration;
import org.jobsite.matching.api.MatchingApiConfiguration;
import org.jobsite.matching.infrastructure.config.MatchingModuleConfiguration;
import org.jobsite.notification.api.NotificationApiConfiguration;
import org.jobsite.notification.infrastructure.config.NotificationModuleConfiguration;
import org.jobsite.partnerintegration.api.PartnerIntegrationApiConfiguration;
import org.jobsite.partnerintegration.infrastructure.config.PartnerIntegrationModuleConfiguration;
import org.jobsite.taxonomy.api.TaxonomyApiConfiguration;
import org.jobsite.taxonomy.infrastructure.config.TaxonomyModuleConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * JobSite modular monolith - the only composition root (Foundations R11). Imports the kernel
 * infrastructure (Foundations §5.8) and each enabled module's {@code <Pkg>ModuleConfiguration}.
 */
@SpringBootApplication
@Import({
  KernelInfrastructureConfiguration.class,
  TaxonomyModuleConfiguration.class,
  TaxonomyApiConfiguration.class,
  DocumentLanguageModuleConfiguration.class,
  DocumentLanguageApiConfiguration.class,
  IdentityAccessModuleConfiguration.class,
  IdentityAccessApiConfiguration.class,
  EmployerModuleConfiguration.class,
  EmployerApiConfiguration.class,
  ContentModuleConfiguration.class,
  ContentApiConfiguration.class,
  JobSeekerProfileModuleConfiguration.class,
  JobSeekerProfileApiConfiguration.class,
  JobPostingModuleConfiguration.class,
  JobPostingApiConfiguration.class,
  PartnerIntegrationModuleConfiguration.class,
  PartnerIntegrationApiConfiguration.class,
  CvJobAnalysisModuleConfiguration.class,
  ActivityTrackingModuleConfiguration.class,
  ActivityTrackingApiConfiguration.class,
  MatchingModuleConfiguration.class,
  MatchingApiConfiguration.class,
  ApplicationTrackingModuleConfiguration.class,
  ApplicationTrackingApiConfiguration.class,
  JobDiscoveryModuleConfiguration.class,
  JobDiscoveryApiConfiguration.class,
  BackOfficeModuleConfiguration.class,
  BackOfficeApiConfiguration.class,
  NotificationModuleConfiguration.class,
  NotificationApiConfiguration.class
})
public class JobSiteApplication {

  public static void main(String[] args) {
    SpringApplication.run(JobSiteApplication.class, args);
  }
}
