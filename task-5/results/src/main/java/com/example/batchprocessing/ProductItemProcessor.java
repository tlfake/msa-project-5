package com.example.batchprocessing;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.batch.item.ItemProcessor;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

public class ProductItemProcessor implements ItemProcessor<Product, Product> {

	private static final Logger log = LoggerFactory.getLogger(ProductItemProcessor.class);

	private final JdbcTemplate jdbcTemplate;
	private final Counter productsProcessedCounter;
	private final Counter productsEnrichedCounter;
	private final Counter productsWithoutLoyalityCounter;

	public ProductItemProcessor(JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
		this.jdbcTemplate = jdbcTemplate;
		this.productsProcessedCounter = Counter.builder("batch_products_processed_total")
			.description("Number of products processed by Spring Batch.")
			.register(meterRegistry);
		this.productsEnrichedCounter = Counter.builder("batch_products_enriched_total")
			.description("Number of products enriched with loyality data.")
			.register(meterRegistry);
		this.productsWithoutLoyalityCounter = Counter.builder("batch_products_without_loyality_total")
			.description("Number of products without matching loyality data.")
			.register(meterRegistry);
	}

    @Override
	public Product process(final Product product) {
		productsProcessedCounter.increment();

		List<Loyality> loyalityRows = jdbcTemplate.query(
			"SELECT productSku, loyalityData FROM loyality_data WHERE productSku = ?",
			new DataClassRowMapper<>(Loyality.class),
			product.productSku()
		);

		boolean enriched = !loyalityRows.isEmpty();
		String productData = loyalityRows.stream()
			.findFirst()
			.map(Loyality::loyalityData)
			.orElse(product.productData());

		if (enriched) {
			productsEnrichedCounter.increment();
		} else {
			productsWithoutLoyalityCounter.increment();
		}

		Product transformedProduct = new Product(
			product.productId(),
			product.productSku(),
			product.productName(),
			product.productAmount(),
			productData
		);

		log.info(
			"batch_product_transformed productId={} productSku={} productName={} sourceProductData={} targetProductData={} enriched={}",
			product.productId(),
			product.productSku(),
			product.productName(),
			product.productData(),
			transformedProduct.productData(),
			enriched
		);

		return transformedProduct;
	}

}
