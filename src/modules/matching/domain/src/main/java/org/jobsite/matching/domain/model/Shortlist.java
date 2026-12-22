package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.event.ShortlistRegenerated;

/** The shortlist of one job (package 5.3). Manual entries survive regeneration (INV-BC11-15). */
public final class Shortlist extends AggregateRoot<JobPostingId> {

  private final EmployerId employerId;
  private final List<ShortlistEntry> entries;
  private final Set<JobSeekerId> manuallyRemoved;
  private GenerationStamp generatedWith;
  private boolean activeView;

  private Shortlist(
      JobPostingId id,
      EmployerId employerId,
      List<ShortlistEntry> entries,
      Set<JobSeekerId> manuallyRemoved,
      GenerationStamp generatedWith,
      boolean activeView,
      long version) {
    super(id, version);
    this.employerId = Objects.requireNonNull(employerId, "employerId");
    this.entries = new ArrayList<>(entries);
    this.manuallyRemoved = new LinkedHashSet<>(manuallyRemoved);
    this.generatedWith = generatedWith;
    this.activeView = activeView;
  }

  /** An empty shortlist in the active view. */
  public static Shortlist open(JobPostingId id, EmployerId employerId) {
    return new Shortlist(id, employerId, List.of(), Set.of(), null, true, 0L);
  }

  public static Shortlist restore(
      JobPostingId id,
      EmployerId employerId,
      List<ShortlistEntry> entries,
      Set<JobSeekerId> manuallyRemoved,
      GenerationStamp generatedWith,
      boolean activeView,
      long version) {
    return new Shortlist(
        id, employerId, entries, manuallyRemoved, generatedWith, activeView, version);
  }

  public EmployerId employerId() {
    return employerId;
  }

  /** Manual entries first (in the order they were added), then generated ones by rank. */
  public List<ShortlistEntry> entries() {
    return Collections.unmodifiableList(entries);
  }

  public Set<JobSeekerId> manuallyRemoved() {
    return Collections.unmodifiableSet(manuallyRemoved);
  }

  public GenerationStamp generatedWith() {
    return generatedWith;
  }

  public boolean activeView() {
    return activeView;
  }

  public boolean contains(JobSeekerId seeker) {
    return entries.stream().anyMatch(e -> e.jobSeekerId().equals(seeker));
  }

  /**
   * Replaces the GENERATED entries by up to {@code size} seekers of {@code rankedEligible},
   * skipping MANUAL entries and manually removed seekers. The rank is the 1-based position in
   * {@code rankedEligible}. Raises {@link ShortlistRegenerated} on the first generation or when new
   * seekers entered.
   */
  public ShortlistRefresh regenerate(
      List<JobSeekerId> rankedEligible, ShortlistSize size, PolicyVersionNumber pv, Instant now) {
    Set<JobSeekerId> previouslyGenerated = new HashSet<>();
    for (ShortlistEntry e : entries) {
      if (e.origin() == EntryOrigin.GENERATED) {
        previouslyGenerated.add(e.jobSeekerId());
      }
    }
    entries.removeIf(e -> e.origin() == EntryOrigin.GENERATED);
    Set<JobSeekerId> manual = new HashSet<>();
    for (ShortlistEntry e : entries) {
      manual.add(e.jobSeekerId());
    }
    Set<JobSeekerId> added = new LinkedHashSet<>();
    int rank = 0;
    for (JobSeekerId candidate : rankedEligible) {
      rank++;
      if (added.size() >= size.value()) {
        break;
      }
      if (manual.contains(candidate)
          || manuallyRemoved.contains(candidate)
          || added.contains(candidate)) {
        continue;
      }
      entries.add(new ShortlistEntry(candidate, EntryOrigin.GENERATED, rank, now, null));
      added.add(candidate);
    }
    boolean first = generatedWith == null;
    Set<JobSeekerId> newlyAdded = new LinkedHashSet<>(added);
    newlyAdded.removeAll(previouslyGenerated);
    this.generatedWith = new GenerationStamp(pv, now);
    if (first || !newlyAdded.isEmpty()) {
      raise(new ShortlistRegenerated(id(), added.size(), newlyAdded, now));
    }
    return new ShortlistRefresh(added.size(), newlyAdded);
  }

  /** Adds a MANUAL entry; a GENERATED one becomes MANUAL and keeps its time (package 5.3). */
  public Result<Void> addManual(JobSeekerId seeker, UserAccountId by, Instant now) {
    for (int i = 0; i < entries.size(); i++) {
      ShortlistEntry e = entries.get(i);
      if (e.jobSeekerId().equals(seeker)) {
        if (e.origin() == EntryOrigin.MANUAL) {
          return Result.failure(MatchingErrors.alreadyOnShortlist());
        }
        entries.remove(i);
        entries.add(
            firstGeneratedIndex(),
            new ShortlistEntry(seeker, EntryOrigin.MANUAL, null, e.addedAt(), by));
        manuallyRemoved.remove(seeker);
        return Result.success();
      }
    }
    entries.add(
        firstGeneratedIndex(), new ShortlistEntry(seeker, EntryOrigin.MANUAL, null, now, by));
    manuallyRemoved.remove(seeker);
    return Result.success();
  }

  private int firstGeneratedIndex() {
    for (int i = 0; i < entries.size(); i++) {
      if (entries.get(i).origin() == EntryOrigin.GENERATED) {
        return i;
      }
    }
    return entries.size();
  }

  /** Removes the entry (any origin) and remembers the seeker so the generator keeps them out. */
  public Result<Void> removeManual(JobSeekerId seeker) {
    if (!entries.removeIf(e -> e.jobSeekerId().equals(seeker))) {
      return Result.failure(MatchingErrors.notOnShortlist());
    }
    manuallyRemoved.add(seeker);
    return Result.success();
  }

  /** System removal (private or deactivated seeker); not remembered. True if it changed. */
  public boolean dropSeeker(JobSeekerId seeker) {
    return entries.removeIf(e -> e.jobSeekerId().equals(seeker));
  }

  /** Purge: forgets the seeker everywhere. True if anything was removed. */
  public boolean forgetSeeker(JobSeekerId seeker) {
    boolean fromEntries = entries.removeIf(e -> e.jobSeekerId().equals(seeker));
    boolean fromRemoved = manuallyRemoved.remove(seeker);
    return fromEntries || fromRemoved;
  }

  public void setActiveView(boolean active) {
    this.activeView = active;
  }
}
