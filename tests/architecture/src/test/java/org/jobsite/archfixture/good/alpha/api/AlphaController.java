package org.jobsite.archfixture.good.alpha.api;

import java.util.UUID;
import org.jobsite.archfixture.good.alpha.api.dto.AlphaResponse;
import org.jobsite.archfixture.good.alpha.api.dto.RegisterAlphaRequest;
import org.jobsite.archfixture.good.alpha.application.query.FindAlpha;
import org.jobsite.archfixture.good.alpha.contracts.api.AlphaView;
import org.jobsite.archfixture.kernel.application.QueryBus;
import org.jobsite.archfixture.kernel.domain.Result;
import org.jobsite.archfixture.kernel.infrastructure.PublicEndpoint;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alphas")
public class AlphaController {
  private final QueryBus queries;

  public AlphaController(QueryBus queries) {
    this.queries = queries;
  }

  @GetMapping("/{alphaId}")
  @PreAuthorize("hasRole('ADMIN')")
  public AlphaResponse get(@PathVariable UUID alphaId) {
    Result<AlphaView> view = queries.ask(new FindAlpha(alphaId));
    return view instanceof Result.Success<AlphaView> s
        ? new AlphaResponse(s.value().alphaId(), s.value().label())
        : null;
  }

  @PostMapping
  @PublicEndpoint
  public AlphaResponse register(@RequestBody RegisterAlphaRequest request) {
    return new AlphaResponse(
        UUID.nameUUIDFromBytes(request.label().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
        request.label());
  }
}
