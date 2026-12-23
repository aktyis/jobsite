package org.jobsite.backoffice.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.employer.contracts.api.EmployerAdminReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.jobsite.jobposting.contracts.api.JobPostingAdminReader;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminCommands;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminReader;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-14 integration context (slice plan rule 17): fakes of the owner {@code
 * contracts.api} interfaces BC-14's ten adapters call (BC-01, BC-04, BC-05, BC-07, BC-08, BC-10,
 * BC-11, BC-02), so that the REAL adapters run (this deviates from the wording "test beans for the
 * ten ports"; the ports are BC-14's own types and their adapters are production code under test),
 * and a {@code @Primary} {@link MutableClock} that starts at the real current time and only ever
 * moves forward. Every fake is the same {@link ScriptedOwners} registry.
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  ScriptedOwners scriptedOwners() {
    ScriptedOwners owners = new ScriptedOwners();
    owners.reset();
    return owners;
  }

  @Bean
  IdentityAdministration fakeIdentityAdministration(ScriptedOwners o) {
    return o.create(IdentityAdministration.class);
  }

  @Bean
  JobSeekerAdminCommands fakeJobSeekerAdminCommands(ScriptedOwners o) {
    return o.create(JobSeekerAdminCommands.class);
  }

  @Bean
  JobSeekerAdminReader fakeJobSeekerAdminReader(ScriptedOwners o) {
    return o.create(JobSeekerAdminReader.class);
  }

  @Bean
  EmployerAdminCommands fakeEmployerAdminCommands(ScriptedOwners o) {
    return o.create(EmployerAdminCommands.class);
  }

  @Bean
  EmployerAdminReader fakeEmployerAdminReader(ScriptedOwners o) {
    return o.create(EmployerAdminReader.class);
  }

  @Bean
  EmployerVerificationReader fakeEmployerVerificationReader(ScriptedOwners o) {
    return o.create(EmployerVerificationReader.class);
  }

  @Bean
  VerificationOfficerCommands fakeVerificationOfficerCommands(ScriptedOwners o) {
    return o.create(VerificationOfficerCommands.class);
  }

  @Bean
  EmployerMembershipReader fakeEmployerMembershipReader(ScriptedOwners o) {
    return o.create(EmployerMembershipReader.class);
  }

  @Bean
  JobPostingModerationApi fakeJobPostingModerationApi(ScriptedOwners o) {
    return o.create(JobPostingModerationApi.class);
  }

  @Bean
  JobPostingAdminReader fakeJobPostingAdminReader(ScriptedOwners o) {
    return o.create(JobPostingAdminReader.class);
  }

  @Bean
  JobPostingReader fakeJobPostingReader(ScriptedOwners o) {
    return o.create(JobPostingReader.class);
  }

  @Bean
  MatchingPolicyAdminApi fakeMatchingPolicyAdminApi(ScriptedOwners o) {
    return o.create(MatchingPolicyAdminApi.class);
  }

  @Bean
  TaxonomyAdministration fakeTaxonomyAdministration(ScriptedOwners o) {
    return o.create(TaxonomyAdministration.class);
  }

  @Bean
  PartnerAdministrationApi fakePartnerAdministrationApi(ScriptedOwners o) {
    return o.create(PartnerAdministrationApi.class);
  }

  @Bean
  PartnerDirectoryReader fakePartnerDirectoryReader(ScriptedOwners o) {
    return o.create(PartnerDirectoryReader.class);
  }

  @Bean
  ActivityReportReader fakeActivityReportReader(ScriptedOwners o) {
    return o.create(ActivityReportReader.class);
  }

  @Bean
  PurgeRunReader fakePurgeRunReader(ScriptedOwners o) {
    return o.create(PurgeRunReader.class);
  }
}
