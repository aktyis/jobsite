/**
 * Infrastructure building blocks (Foundations §5.8), Spring: {@link
 * org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration} (imported by the
 * host and by integration tests), {@link
 * org.jobsite.buildingblocks.infrastructure.ModuleDescriptor}, {@link
 * org.jobsite.buildingblocks.infrastructure.EventPublisherFactory}, {@link
 * org.jobsite.buildingblocks.infrastructure.ResultResponses} and {@link
 * org.jobsite.buildingblocks.infrastructure.PublicEndpoint}.
 *
 * <p>Sub-packages (no sub-package depends on this root package): {@code messaging} (buses, outbox,
 * inbox), {@code web} (correlation id, problem+json), {@code security} (filter chain, {@code
 * CurrentUser}), {@code json} (Jackson support for kernel types).
 */
package org.jobsite.buildingblocks.infrastructure;
