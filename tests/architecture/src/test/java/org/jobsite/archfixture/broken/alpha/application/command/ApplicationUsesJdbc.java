package org.jobsite.archfixture.broken.alpha.application.command;

import java.sql.Connection;

/** R06: java.sql only in infrastructure. */
public final class ApplicationUsesJdbc {
  Connection connection;
}
