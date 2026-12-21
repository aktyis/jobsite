package org.jobsite.jobseekerprofile.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * BC-04 REST layer (Foundations §3.1 fixed class): controllers and the module's problem mapping.
 */
@Configuration(proxyBeanMethods = false)
@Import({
  RegistrationController.class,
  SeekerProfileController.class,
  SeekerDocumentController.class,
  PublicProfileController.class,
  AdminAccountDeletionController.class,
  JobSeekerProblemAdvice.class
})
public class JobSeekerProfileApiConfiguration {}
