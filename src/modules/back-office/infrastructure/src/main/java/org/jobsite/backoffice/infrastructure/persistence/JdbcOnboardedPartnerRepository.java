package org.jobsite.backoffice.infrastructure.persistence;

import java.util.List;
import java.util.Objects;
import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.repository.OnboardedPartnerRepository;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Partners that registered (#34). */
public final class JdbcOnboardedPartnerRepository implements OnboardedPartnerRepository {

  private final JdbcClient jdbc;

  public JdbcOnboardedPartnerRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  /** {@code ON CONFLICT DO NOTHING}: a redelivered #34 must not abort the inbox transaction. */
  @Override
  public boolean insertIfAbsent(OnboardedPartnerEntry e) {
    return jdbc.sql(
                "INSERT INTO "
                    + Sql.T
                    + "onboarded_partner (partner_id, organization_name, onboarded_at) VALUES"
                    + " (:id, :name, :at) ON CONFLICT (partner_id) DO NOTHING")
            .param("id", e.partnerId().value())
            .param("name", e.organizationName())
            .param("at", Sql.ts(e.onboardedAt()))
            .update()
        == 1;
  }

  @Override
  public PagedItems<OnboardedPartnerEntry> page(int page, int size) {
    long total =
        jdbc.sql("SELECT count(*) FROM " + Sql.T + "onboarded_partner").query(Long.class).single();
    List<OnboardedPartnerEntry> items =
        jdbc.sql(
                "SELECT partner_id, organization_name, onboarded_at FROM "
                    + Sql.T
                    + "onboarded_partner ORDER BY onboarded_at DESC, partner_id LIMIT :limit"
                    + " OFFSET :offset")
            .param("limit", size)
            .param("offset", (long) page * size)
            .query((rs, n) ->
                new OnboardedPartnerEntry(
                    new PartnerId(Sql.uuid(rs, "partner_id")),
                    rs.getString("organization_name"),
                    Sql.instant(rs, "onboarded_at")))
            .list();
    return new PagedItems<>(items, total);
  }
}
