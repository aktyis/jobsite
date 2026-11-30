package org.jobsite.host;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** JobSite modular monolith - the only composition root (Foundations R11). */
@SpringBootApplication
public class JobSiteApplication {

  public static void main(String[] args) {
    SpringApplication.run(JobSiteApplication.class, args);
  }
}
