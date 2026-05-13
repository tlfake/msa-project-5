package com.example.batchprocessing;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/batch")
public class BatchJobController {

	private static final Logger log = LoggerFactory.getLogger(BatchJobController.class);

	private final JobLauncher jobLauncher;
	private final Job importProductJob;
	private final Tracer tracer;

	public BatchJobController(JobLauncher jobLauncher, Job importProductJob, Tracer tracer) {
		this.jobLauncher = jobLauncher;
		this.importProductJob = importProductJob;
		this.tracer = tracer;
	}

	@PostMapping("/import-products")
	public ResponseEntity<BatchJobLaunchResponse> importProducts(HttpServletRequest request) throws Exception {
		long requestedAt = System.currentTimeMillis();
		String uri = request.getRequestURI();
		String traceparent = request.getHeader("traceparent");

		log.info(
			"batch_job_launch_requested jobName={} uri={} traceparent={}",
			importProductJob.getName(),
			uri,
			traceparent
		);

		JobParameters parameters = new JobParametersBuilder()
			.addLong("requestedAt", requestedAt)
			.toJobParameters();

		JobExecution execution = jobLauncher.run(importProductJob, parameters);
		TraceContext traceContext = currentTraceContext();
		long durationMillis = calculateDurationMillis(execution.getStartTime(), execution.getEndTime());

		log.info(
			"batch_job_launch_completed jobName={} executionId={} status={} durationMillis={} uri={}",
			importProductJob.getName(),
			execution.getId(),
			execution.getStatus().name().toLowerCase(),
			durationMillis,
			uri
		);

		return ResponseEntity.ok(
			new BatchJobLaunchResponse(
				importProductJob.getName(),
				execution.getId(),
				execution.getStatus().name().toLowerCase(),
				uri,
				durationMillis,
				traceContext == null ? null : traceContext.traceId(),
				traceContext == null ? null : traceContext.spanId()
			)
		);
	}

	private TraceContext currentTraceContext() {
		Span currentSpan = tracer.currentSpan();
		return currentSpan == null ? null : currentSpan.context();
	}

	private long calculateDurationMillis(LocalDateTime startTime, LocalDateTime endTime) {
		if (startTime == null || endTime == null) {
			return 0;
		}
		return Duration.between(startTime, endTime).toMillis();
	}
}
