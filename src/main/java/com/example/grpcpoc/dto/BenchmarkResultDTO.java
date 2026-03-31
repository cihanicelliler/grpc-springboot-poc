package com.example.grpcpoc.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.util.Map;

/**
 * Result DTO returned by /api/benchmark/run.
 * Contains per-protocol performance metrics and a head-to-head comparison.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BenchmarkResultDTO {

    private int iterations;
    private ProtocolStats grpc;
    private ProtocolStats rest;
    private Comparison comparison;
    private String summary;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ProtocolStats {
        private String protocol;
        private int totalOperations;
        private double avgLatencyMs;
        private double minLatencyMs;
        private double maxLatencyMs;
        private double p95LatencyMs;
        private double p99LatencyMs;
        private long totalDurationMs;
        private double operationsPerSecond;
        private long totalRequestBytes;
        private long totalResponseBytes;
        private double avgRequestBytes;
        private double avgResponseBytes;
        private int successCount;
        private int errorCount;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Comparison {
        /** gRPC latency as % of REST latency — <100% means gRPC is faster */
        private double latencyRatio;
        /** gRPC throughput / REST throughput */
        private double throughputRatio;
        /** gRPC payload bytes / REST payload bytes */
        private double payloadSizeRatio;
        private String fasterProtocol;
        private String higherThroughputProtocol;
        private String smallerPayloadProtocol;
        private Map<String, String> advantages;
    }
}
