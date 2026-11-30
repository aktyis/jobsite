package org.jobsite.archfixture.broken.alpha.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;

/** R02: no com.fasterxml in application. */
public final class ApplicationUsesJackson {
  ObjectMapper mapper;
}
