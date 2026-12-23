package org.jobsite.jobseekerprofile.domain.model;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

/** An amount in a currency (recent salary). */
public record Money(BigDecimal amount, Currency currency) {

  public Money {
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(currency, "currency");
  }
}
