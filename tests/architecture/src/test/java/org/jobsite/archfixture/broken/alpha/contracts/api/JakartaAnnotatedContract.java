package org.jobsite.archfixture.broken.alpha.contracts.api;

import jakarta.persistence.Embeddable;

/** R07: no jakarta in contracts. */
@Embeddable
public record JakartaAnnotatedContract(String value) {}
