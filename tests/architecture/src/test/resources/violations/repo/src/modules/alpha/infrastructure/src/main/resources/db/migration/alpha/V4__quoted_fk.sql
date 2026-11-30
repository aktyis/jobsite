ALTER TABLE alpha.order_line
  ADD CONSTRAINT order_line_thing_fk FOREIGN KEY (beta_id) REFERENCES "Beta"."thing" (id);
