-- Baseline release 1, all environments (package §11; INV-BC02-09 exception: no outbox row).
-- Published by the reserved nil UUID, no change set: 16 GOVERNORATE + 5 LANGUAGE_LEVEL items.
INSERT INTO taxonomy_release (version, change_set_id, published_by, published_at)
  VALUES (1, NULL, '00000000-0000-0000-0000-000000000000', TIMESTAMPTZ '2026-12-03 00:00:00+00');

INSERT INTO reference_list_item (list_key, code, label_ar, label_en, sort_order, attributes, status, introduced_in_version) VALUES
  ('GOVERNORATE', 'PS-JEN', 'جنين', 'Jenin', 1, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-TBS', 'طوباس', 'Tubas', 2, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-TKM', 'طولكرم', 'Tulkarm', 3, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-NBS', 'نابلس', 'Nablus', 4, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-QQA', 'قلقيلية', 'Qalqilya', 5, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-SLT', 'سلفيت', 'Salfit', 6, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-RBH', 'رام الله والبيرة', 'Ramallah and Al-Bireh', 7, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-JRH', 'أريحا والأغوار', 'Jericho and Al-Aghwar', 8, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-JEM', 'القدس', 'Jerusalem', 9, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-BTH', 'بيت لحم', 'Bethlehem', 10, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-HBN', 'الخليل', 'Hebron', 11, '{"region": "WEST_BANK"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-NGZ', 'شمال غزة', 'North Gaza', 12, '{"region": "GAZA"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-GZA', 'غزة', 'Gaza', 13, '{"region": "GAZA"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-DEB', 'دير البلح', 'Deir al-Balah', 14, '{"region": "GAZA"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-KYS', 'خان يونس', 'Khan Yunis', 15, '{"region": "GAZA"}', 'ACTIVE', 1),
  ('GOVERNORATE', 'PS-RFH', 'رفح', 'Rafah', 16, '{"region": "GAZA"}', 'ACTIVE', 1),
  ('LANGUAGE_LEVEL', 'BASIC', 'أساسي', 'Basic', 1, '{}', 'ACTIVE', 1),
  ('LANGUAGE_LEVEL', 'INTERMEDIATE', 'متوسط', 'Intermediate', 2, '{}', 'ACTIVE', 1),
  ('LANGUAGE_LEVEL', 'ADVANCED', 'متقدم', 'Advanced', 3, '{}', 'ACTIVE', 1),
  ('LANGUAGE_LEVEL', 'FLUENT', 'طليق', 'Fluent', 4, '{}', 'ACTIVE', 1),
  ('LANGUAGE_LEVEL', 'NATIVE', 'لغة أم', 'Native', 5, '{}', 'ACTIVE', 1);

INSERT INTO taxonomy_release_change (version, seq, item_type, item_code, change_type) VALUES
  (1, 1, 'REFERENCE_ITEM', 'GOVERNORATE:PS-JEN', 'ADDED'),
  (1, 2, 'REFERENCE_ITEM', 'GOVERNORATE:PS-TBS', 'ADDED'),
  (1, 3, 'REFERENCE_ITEM', 'GOVERNORATE:PS-TKM', 'ADDED'),
  (1, 4, 'REFERENCE_ITEM', 'GOVERNORATE:PS-NBS', 'ADDED'),
  (1, 5, 'REFERENCE_ITEM', 'GOVERNORATE:PS-QQA', 'ADDED'),
  (1, 6, 'REFERENCE_ITEM', 'GOVERNORATE:PS-SLT', 'ADDED'),
  (1, 7, 'REFERENCE_ITEM', 'GOVERNORATE:PS-RBH', 'ADDED'),
  (1, 8, 'REFERENCE_ITEM', 'GOVERNORATE:PS-JRH', 'ADDED'),
  (1, 9, 'REFERENCE_ITEM', 'GOVERNORATE:PS-JEM', 'ADDED'),
  (1, 10, 'REFERENCE_ITEM', 'GOVERNORATE:PS-BTH', 'ADDED'),
  (1, 11, 'REFERENCE_ITEM', 'GOVERNORATE:PS-HBN', 'ADDED'),
  (1, 12, 'REFERENCE_ITEM', 'GOVERNORATE:PS-NGZ', 'ADDED'),
  (1, 13, 'REFERENCE_ITEM', 'GOVERNORATE:PS-GZA', 'ADDED'),
  (1, 14, 'REFERENCE_ITEM', 'GOVERNORATE:PS-DEB', 'ADDED'),
  (1, 15, 'REFERENCE_ITEM', 'GOVERNORATE:PS-KYS', 'ADDED'),
  (1, 16, 'REFERENCE_ITEM', 'GOVERNORATE:PS-RFH', 'ADDED'),
  (1, 17, 'REFERENCE_ITEM', 'LANGUAGE_LEVEL:BASIC', 'ADDED'),
  (1, 18, 'REFERENCE_ITEM', 'LANGUAGE_LEVEL:INTERMEDIATE', 'ADDED'),
  (1, 19, 'REFERENCE_ITEM', 'LANGUAGE_LEVEL:ADVANCED', 'ADDED'),
  (1, 20, 'REFERENCE_ITEM', 'LANGUAGE_LEVEL:FLUENT', 'ADDED'),
  (1, 21, 'REFERENCE_ITEM', 'LANGUAGE_LEVEL:NATIVE', 'ADDED');

UPDATE reference_list SET version = 1 WHERE list_key IN ('GOVERNORATE', 'LANGUAGE_LEVEL');
