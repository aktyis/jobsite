package org.jobsite.taxonomy.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * A named list of reference values (BC-02 §5.4). Enforces INV-BC02-07 (codes unique within the
 * list; distinct orders among ACTIVE items of an ordered list) and INV-BC02-15 (declared attributes
 * only, required ones present). Items are retired, never removed.
 */
public final class ReferenceList extends AggregateRoot<ReferenceListKey> {

  private final Map<String, ReferenceItem> items = new LinkedHashMap<>();

  private ReferenceList(ReferenceListKey key, long version, List<ReferenceItem> items) {
    super(key, version);
    for (ReferenceItem item : items) {
      this.items.put(item.code().value(), item);
    }
  }

  /** A list with no items (lists are fixed by code; a never-saved list is empty, TS-6). */
  public static ReferenceList empty(ReferenceListKey key) {
    return new ReferenceList(key, 0, List.of());
  }

  /** Rehydration from persistence. */
  public static ReferenceList rehydrate(
      ReferenceListKey key, List<ReferenceItem> items, long version) {
    return new ReferenceList(key, version, items);
  }

  /** A deep copy (working copy for a simulated or applied release). */
  public ReferenceList copy() {
    return new ReferenceList(
        id(), version(), items.values().stream().map(ReferenceItem::copy).toList());
  }

  public ReferenceListKey key() {
    return id();
  }

  public boolean ordered() {
    return id().ordered();
  }

  /** All items, ordered by {@code order}, then code. */
  public List<ReferenceItem> items() {
    List<ReferenceItem> sorted = new ArrayList<>(items.values());
    sorted.sort(Comparator.comparingInt(ReferenceItem::order).thenComparing(i -> i.code().value()));
    return List.copyOf(sorted);
  }

  public Optional<ReferenceItem> item(ReferenceCode code) {
    return Optional.ofNullable(items.get(code.value()));
  }

  /** Checks an addition: attributes, then code uniqueness, then order. */
  public Result<Void> canAdd(ReferenceCode code, int order, Map<String, String> attributes) {
    Result<Void> attrs = id().checkAttributes(attributes);
    if (attrs.isFailure()) {
      return attrs;
    }
    if (items.containsKey(code.value())) {
      return Result.failure(TaxonomyErrors.codeAlreadyExists());
    }
    return checkOrder(code, order);
  }

  /** Adds an ACTIVE item introduced in {@code version}. */
  public Result<Void> addItem(
      ReferenceCode code,
      LocalizedText label,
      int order,
      Map<String, String> attributes,
      TaxonomyVersion version) {
    Result<Void> check = canAdd(code, order, attributes);
    if (check.isSuccess()) {
      items.put(code.value(), ReferenceItem.added(code, label, order, attributes, version));
    }
    return check;
  }

  /**
   * Checks that the item exists and still accepts a change: a RETIRED item is final (INV-BC02-04,
   * G-W1-BC02-RETIRED) → {@code TAXONOMY_ITEM_ALREADY_RETIRED}.
   */
  public Result<Void> canRename(ReferenceCode code) {
    ReferenceItem item = items.get(code.value());
    if (item == null) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    if (!item.isActive()) {
      return Result.failure(TaxonomyErrors.itemAlreadyRetired());
    }
    return Result.success();
  }

  /**
   * Checks a change of order and/or attributes ({@code null} = unchanged) of an ACTIVE item
   * (INV-BC02-04, -07, -15).
   */
  public Result<Void> canChange(ReferenceCode code, Integer order, Map<String, String> attributes) {
    Result<Void> changeable = canRename(code);
    if (changeable.isFailure()) {
      return changeable;
    }
    if (attributes != null) {
      Result<Void> attrs = id().checkAttributes(attributes);
      if (attrs.isFailure()) {
        return attrs;
      }
    }
    return order == null ? Result.success() : checkOrder(code, order);
  }

  /** Changes order and/or attributes of an item (reported as RENAMED, BC02-Q01). */
  public Result<Void> changeItem(
      ReferenceCode code, Integer order, Map<String, String> attributes) {
    Result<Void> check = canChange(code, order, attributes);
    if (check.isSuccess()) {
      items.get(code.value()).change(order, attributes);
    }
    return check;
  }

  /** Renames an ACTIVE item (INV-BC02-04). */
  public Result<Void> renameItem(ReferenceCode code, LocalizedText label) {
    Result<Void> check = canRename(code);
    if (check.isSuccess()) {
      items.get(code.value()).rename(label);
    }
    return check;
  }

  /** Retires an ACTIVE item. */
  public Result<Void> retireItem(ReferenceCode code, TaxonomyVersion version) {
    ReferenceItem item = items.get(code.value());
    if (item == null) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    if (!item.isActive()) {
      return Result.failure(TaxonomyErrors.itemAlreadyRetired());
    }
    item.retire(version);
    return Result.success();
  }

  private Result<Void> checkOrder(ReferenceCode code, int order) {
    if (order < 0) {
      return Result.failure(TaxonomyErrors.orderInvalid());
    }
    if (ordered()) {
      for (ReferenceItem other : items.values()) {
        if (other.isActive() && other.order() == order && !other.code().equals(code)) {
          return Result.failure(TaxonomyErrors.orderInvalid());
        }
      }
    }
    return Result.success();
  }
}
