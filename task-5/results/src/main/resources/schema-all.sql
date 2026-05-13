CREATE TABLE products  (
    productId BIGINT NOT NULL PRIMARY KEY,
    productSku BIGINT NOT NULL,
    productName VARCHAR(20),
    productAmount BIGINT,
    productData VARCHAR(120)
);

CREATE TABLE loyality_data  (
    productSku BIGINT NOT NULL PRIMARY KEY,
    loyalityData VARCHAR(120)
);

COPY loyality_data(productSku, loyalityData)
FROM '/docker-entrypoint-initdb.d/loyality_data.csv'
WITH (FORMAT csv);
