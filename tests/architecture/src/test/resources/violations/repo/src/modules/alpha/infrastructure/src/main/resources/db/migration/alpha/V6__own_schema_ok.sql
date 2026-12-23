-- Legal: only the own schema is qualified. Mentions of beta.beta in comments
/* and in block comments: beta.beta REFERENCES beta.x */
-- or in string literals must not be reported.
CREATE TABLE alpha.item (
  id       uuid PRIMARY KEY,
  order_id uuid NOT NULL REFERENCES alpha.order_line (id),
  beta_id  uuid NOT NULL,             -- other module referenced by ID only, no FK
  note     text DEFAULT 'see beta.beta'
);
CREATE INDEX item_order_idx ON alpha.item (order_id);
COMMENT ON TABLE alpha.item IS 'REFERENCES beta.beta is only text here';
