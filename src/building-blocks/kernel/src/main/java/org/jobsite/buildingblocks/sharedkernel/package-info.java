/**
 * Shared-kernel value types (Foundations §5.2): typed IDs used across modules, taxonomy codes,
 * reference-data value objects and the security types {@link
 * org.jobsite.buildingblocks.sharedkernel.Role}, {@link
 * org.jobsite.buildingblocks.sharedkernel.Actor}, {@link
 * org.jobsite.buildingblocks.sharedkernel.ActorType} and {@link
 * org.jobsite.buildingblocks.sharedkernel.CurrentUser}. No module redefines them (ArchUnit R25).
 *
 * <p>Pattern for every value object built from outside input: {@code static Result<T> of(...)}
 * returns a failure for invalid input; the canonical constructor checks the same rules and throws
 * {@link IllegalArgumentException} (a bypass is a bug). JDK only.
 */
package org.jobsite.buildingblocks.sharedkernel;
