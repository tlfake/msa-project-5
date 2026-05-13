package com.example.batchprocessing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.batch.item.ItemProcessor;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

public class ProductItemProcessor implements ItemProcessor<Product, Product> {

	private static final Logger log = LoggerFactory.getLogger(ProductItemProcessor.class);

	private final JdbcTemplate jdbcTemplate;

	public ProductItemProcessor(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

    @Override
	public Product process(final Product product) {
		List<Loyality> loyalityRows = jdbcTemplate.query(
			"SELECT productSku, loyalityData FROM loyality_data WHERE productSku = ?",
			new DataClassRowMapper<>(Loyality.class),
			product.productSku()
		);

		String productData = loyalityRows.stream()
			.findFirst()
			.map(Loyality::loyalityData)
			.orElse(product.productData());

		Product transformedProduct = new Product(
			product.productId(),
			product.productSku(),
			product.productName(),
			product.productAmount(),
			productData
		);

		log.info("Transforming ({}) into ({})", product, transformedProduct);

		return transformedProduct;
	}

}
