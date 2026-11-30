CREATE VIEW alpha.joined AS
  SELECT o.id FROM alpha.order_line o JOIN beta.beta b ON b.id = o.beta_id;
INSERT INTO public.audit (id) VALUES (gen_random_uuid());
