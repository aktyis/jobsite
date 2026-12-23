/**
 * Test-only fixtures for the architecture rules (Foundations §4: "a fixture package
 * org.jobsite.archfixture.. that is excluded from the real check").
 *
 * <ul>
 *   <li>{@code kernel}: a minimal fake shared kernel (the real one is written in step 1.4);
 *   <li>{@code good}: modules that follow every rule (positive control, no false positives);
 *   <li>{@code broken}: deliberately broken modules, at least one offender per rule;
 *   <li>{@code brokenkernel}: deliberately broken kernel classes (K01, R12).
 * </ul>
 *
 * <p>Never copy anything from {@code broken} into {@code src/}.
 */
package org.jobsite.archfixture;
