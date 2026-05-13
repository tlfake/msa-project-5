package com.example.batchprocessing;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class JobCompletionNotificationListener implements JobExecutionListener {

	private static final Logger log = LoggerFactory.getLogger(JobCompletionNotificationListener.class);

	private final JdbcTemplate jdbcTemplate;
	private final MeterRegistry meterRegistry;
	private final AtomicInteger lastJobSuccess = new AtomicInteger(-1);
	private final AtomicLong lastJobDurationMillis = new AtomicLong(0);

	public JobCompletionNotificationListener(JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
		this.jdbcTemplate = jdbcTemplate;
		this.meterRegistry = meterRegistry;

		Gauge.builder("batch_job_last_success", lastJobSuccess, AtomicInteger::get)
			.description("Last Spring Batch job status: 1 for success, 0 for failure.")
			.tag("job", "importProductJob")
			.register(meterRegistry);

		Gauge.builder("batch_job_last_duration_milliseconds", lastJobDurationMillis, AtomicLong::get)
			.description("Last Spring Batch job duration in milliseconds.")
			.tag("job", "importProductJob")
			.register(meterRegistry);
	}

	@Override
	public void afterJob(JobExecution jobExecution) {
		String jobName = jobExecution.getJobInstance().getJobName();
		String status = jobExecution.getStatus().name().toLowerCase();
		long durationMillis = calculateDurationMillis(jobExecution.getStartTime(), jobExecution.getEndTime());
		long productsLoaded = countLoadedProducts();

		lastJobSuccess.set(jobExecution.getStatus() == BatchStatus.COMPLETED ? 1 : 0);
		lastJobDurationMillis.set(durationMillis);
		Counter.builder("batch_job_runs_total")
			.description("Number of Spring Batch job executions by status.")
			.tag("job", jobName)
			.tag("status", status)
			.register(meterRegistry)
			.increment();

		log.info(
			"batch_job_finished jobName={} status={} durationMillis={} productsLoaded={}",
			jobName,
			status,
			durationMillis,
			productsLoaded
		);

		if (jobExecution.getStatus() == BatchStatus.COMPLETED) {
			log.info("JOB FINISHED. Verifying transformed products in PostgreSQL.");

			jdbcTemplate
				.query(
					"SELECT productId, productSku, productName, productAmount, productData FROM products ORDER BY productId",
					new DataClassRowMapper<>(Product.class)
				)
				.forEach(product -> log.info("Loaded product <{}>", product));
		}
	}

	private long calculateDurationMillis(LocalDateTime startTime, LocalDateTime endTime) {
		if (startTime == null || endTime == null) {
			return 0;
		}
		return Duration.between(startTime, endTime).toMillis();
	}

	private long countLoadedProducts() {
		Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM products", Long.class);
		return count == null ? 0 : count;
	}
}
