package org.jobsite.backoffice.infrastructure.adapter;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.backoffice.domain.model.MatchingPolicySummary;
import org.jobsite.backoffice.domain.port.MatchingPolicyPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.springframework.beans.factory.ObjectProvider;

/** BC-11 matching policy administration (package 9.2). */
public final class MatchingPolicyPortAdapter implements MatchingPolicyPort {

  private final ObjectProvider<MatchingPolicyAdminApi> api;

  public MatchingPolicyPortAdapter(ObjectProvider<MatchingPolicyAdminApi> api) {
    this.api = Objects.requireNonNull(api, "api");
  }

  private static final String OWNER = "matching";

  @Override
  public Result<Integer> adjust(
      Map<MatchingFactor, BigDecimal> weights, int threshold, String reason, AdminId admin) {
    Map<String, BigDecimal> byName = new LinkedHashMap<>();
    weights.forEach((factor, weight) -> byName.put(factor.name(), weight));
    return Upstream.call(OWNER, () -> Upstream.get(api).adjust(byName, threshold, reason, admin));
  }

  @Override
  public Result<Integer> rollBack(int toVersion, String reason, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(api).rollBack(toVersion, reason, admin));
  }

  @Override
  public Result<MatchingPolicySummary> activePolicy() {
    return Upstream.read(OWNER, () -> map(Upstream.get(api).activePolicy()));
  }

  @Override
  public Result<List<MatchingPolicySummary>> history() {
    return Upstream.read(
        OWNER,
        () -> Upstream.get(api).history().stream().map(MatchingPolicyPortAdapter::map).toList());
  }

  private static MatchingPolicySummary map(MatchingPolicyView v) {
    Map<MatchingFactor, BigDecimal> weights = new EnumMap<>(MatchingFactor.class);
    v.weights().forEach((name, weight) -> weights.put(MatchingFactor.valueOf(name), weight));
    return new MatchingPolicySummary(
        v.version(), v.status(), weights, v.threshold(), v.reason(), v.changedAt());
  }
}
