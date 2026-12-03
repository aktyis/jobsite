-- tests/modules/taxonomy/integration: test-only consumer of TaxonomyUpdated (#36), see
-- ProbeConsumerModule. One row per committed handler invocation, in commit order.
CREATE TABLE received (
  seq              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id         uuid         NOT NULL,
  taxonomy_version bigint       NOT NULL,
  aggregate_id     varchar(200) NOT NULL,
  change_count     int          NOT NULL
);
