-- R23: cross-schema foreign key
CREATE TABLE alpha.order_line (
  id      uuid PRIMARY KEY,
  beta_id uuid NOT NULL REFERENCES beta.beta (id)
);
