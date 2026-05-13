package com.example.batchprocessing;

public record BatchJobLaunchResponse(
	String jobName,
	Long executionId,
	String status,
	String uri,
	long durationMillis,
	String traceId,
	String spanId
) {
}
