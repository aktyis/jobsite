/**
 * Test fixtures shared by every test suite (Foundations §5.9): {@link
 * org.jobsite.buildingblocks.testing.MutableClock}, {@link
 * org.jobsite.buildingblocks.testing.SequentialIdGenerator}, {@link
 * org.jobsite.buildingblocks.testing.RecordingEventPublisher}, {@link
 * org.jobsite.buildingblocks.testing.InMemoryBus}, {@link
 * org.jobsite.buildingblocks.testing.TestActors}, {@link
 * org.jobsite.buildingblocks.testing.EnvelopeFactory} and the singleton Testcontainers {@link
 * org.jobsite.buildingblocks.testing.PostgresTestContainer} / {@link
 * org.jobsite.buildingblocks.testing.OpenSearchTestContainer}. Test classpath only, never in the
 * production jar (exempt from ArchUnit R6/R11, questions.md §J Q-8).
 */
package org.jobsite.buildingblocks.testing;
