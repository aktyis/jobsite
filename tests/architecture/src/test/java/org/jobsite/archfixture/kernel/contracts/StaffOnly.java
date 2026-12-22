package org.jobsite.archfixture.kernel.contracts;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Fake kernel marker of staff-only contracts (R26). */
@Retention(RetentionPolicy.RUNTIME)
@Target(java.lang.annotation.ElementType.TYPE)
public @interface StaffOnly {}
