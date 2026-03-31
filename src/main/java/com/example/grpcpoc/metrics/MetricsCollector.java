package com.example.grpcpoc.metrics;

import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * Central in-memory metrics store.
 *
 * Tracks per-call data for GRPC and REST protocols:
 *   - call latency (nanoseconds)
 *   - request payload size (bytes)
 *   - response payload size (bytes)
 *   - per-method breakdown
 *
 * Thread-safe: ConcurrentHashMap + CopyOnWriteArrayList.
 */
@Component
public class MetricsCollector {

    /** Individual call record */
    public record CallRecord(
            String protocol,
            String method,
            long latencyNs,
            int requestBytes,
            int responseBytes,
            boolean success
    ) {}

    /** Per-protocol aggregated summary */
    @Getter
    public static class ProtocolSummary {
        private final String protocol;
        private final long callCount;
        private final long successCount;
        private final long errorCount;
        private final double avgLatencyMs;
        private final double minLatencyMs;
        private final double maxLatencyMs;
        private final double p95LatencyMs;
        private final double p99LatencyMs;
        private final long totalRequestBytes;
        private final long totalResponseBytes;
        private final double avgRequestBytes;
        private final double avgResponseBytes;
        private final Map<String, Long> callsPerMethod;

        public ProtocolSummary(String protocol, List<CallRecord> records) {
            this.protocol = protocol;
            this.callCount = records.size();
            this.successCount = records.stream().filter(CallRecord::success).count();
            this.errorCount = callCount - successCount;

            List<Double> latenciesMs = records.stream()
                    .mapToLong(CallRecord::latencyNs)
                    .mapToDouble(ns -> ns / 1_000_000.0)
                    .boxed()
                    .sorted()
                    .collect(Collectors.toList());

            this.avgLatencyMs = latenciesMs.stream()
                    .mapToDouble(Double::doubleValue).average().orElse(0.0);
            this.minLatencyMs = latenciesMs.isEmpty() ? 0.0 : latenciesMs.get(0);
            this.maxLatencyMs = latenciesMs.isEmpty() ? 0.0 : latenciesMs.get(latenciesMs.size() - 1);
            this.p95LatencyMs = percentile(latenciesMs, 95);
            this.p99LatencyMs = percentile(latenciesMs, 99);

            this.totalRequestBytes  = records.stream().mapToLong(CallRecord::requestBytes).sum();
            this.totalResponseBytes = records.stream().mapToLong(CallRecord::responseBytes).sum();
            this.avgRequestBytes    = callCount > 0 ? (double) totalRequestBytes / callCount : 0.0;
            this.avgResponseBytes   = callCount > 0 ? (double) totalResponseBytes / callCount : 0.0;

            this.callsPerMethod = records.stream()
                    .collect(Collectors.groupingBy(CallRecord::method, Collectors.counting()));
        }

        private static double percentile(List<Double> sorted, int pct) {
            if (sorted.isEmpty()) return 0.0;
            int index = (int) Math.ceil(pct / 100.0 * sorted.size()) - 1;
            return sorted.get(Math.max(0, Math.min(index, sorted.size() - 1)));
        }
    }

    // ─────────────────────────────────────────────
    //  Storage
    // ─────────────────────────────────────────────

    private final Map<String, List<CallRecord>> records = new ConcurrentHashMap<>();

    public MetricsCollector() {
        records.put("GRPC", new CopyOnWriteArrayList<>());
        records.put("REST", new CopyOnWriteArrayList<>());
    }

    // ─────────────────────────────────────────────
    //  Record a call
    // ─────────────────────────────────────────────

    public void recordCall(String protocol, String method, long latencyNs,
                           int requestBytes, int responseBytes, boolean success) {
        records.computeIfAbsent(protocol, k -> new CopyOnWriteArrayList<>())
               .add(new CallRecord(protocol, method, latencyNs, requestBytes, responseBytes, success));
    }

    // ─────────────────────────────────────────────
    //  Query
    // ─────────────────────────────────────────────

    /** Returns aggregated summary for all tracked protocols. */
    public Map<String, ProtocolSummary> getSummary() {
        Map<String, ProtocolSummary> result = new LinkedHashMap<>();
        records.forEach((proto, recs) -> {
            if (!recs.isEmpty()) {
                result.put(proto, new ProtocolSummary(proto, new ArrayList<>(recs)));
            }
        });
        return result;
    }

    /** Returns raw call records for a given protocol. */
    public List<CallRecord> getRecords(String protocol) {
        return List.copyOf(records.getOrDefault(protocol, List.of()));
    }

    /** Resets all accumulated metrics. */
    public void reset() {
        records.forEach((proto, list) -> list.clear());
    }

    /** Returns total call count across all protocols. */
    public long getTotalCallCount() {
        return records.values().stream().mapToLong(List::size).sum();
    }
}
