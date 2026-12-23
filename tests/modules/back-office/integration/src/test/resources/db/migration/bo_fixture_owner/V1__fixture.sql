-- tests/modules/back-office/integration: test owner module "bo-fixture-owner" for T-BC14-I10.
-- One row per committed FixtureOwnerCommit; the kernel Flyway runs this location for the module.
CREATE TABLE item (
  id    uuid         PRIMARY KEY,
  label varchar(100) NOT NULL
);
