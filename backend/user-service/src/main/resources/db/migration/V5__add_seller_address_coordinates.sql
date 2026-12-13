ALTER TABLE seller_addresses
  ADD COLUMN latitude NUMERIC(10, 7),
  ADD COLUMN longitude NUMERIC(10, 7),
  ADD CONSTRAINT ck_seller_address_latitude
    CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90),
  ADD CONSTRAINT ck_seller_address_longitude
    CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180),
  ADD CONSTRAINT ck_seller_address_coordinates_pair
    CHECK ((latitude IS NULL) = (longitude IS NULL));
