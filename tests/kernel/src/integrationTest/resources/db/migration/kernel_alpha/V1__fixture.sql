-- tests/kernel fixture module "kernel-alpha" (publisher). Unqualified names: Flyway sets
-- search_path to the module schema (Foundations §7.4 item 2).
CREATE TABLE item (
  id      uuid         PRIMARY KEY,
  label   varchar(100) NOT NULL,
  version bigint       NOT NULL DEFAULT 0
);
