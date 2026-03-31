package com.example.grpcpoc.benchmark;

import com.example.grpcpoc.dto.BenchmarkResultDTO;
import com.example.grpcpoc.metrics.MetricsCollector;
import com.example.grpcpoc.proto.*;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Benchmark controller that runs identical CRUD cycles on both gRPC and REST
 * and returns a side-by-side performance comparison.
 *
 * Endpoints:
 *   GET    /api/benchmark/run?iterations=50   — run benchmark and return results
 *   GET    /api/benchmark/metrics             — return accumulated MetricsCollector data
 *   DELETE /api/benchmark/reset               — reset accumulated metrics
 */
@RestController
@RequestMapping("/api/benchmark")
@RequiredArgsConstructor
@Slf4j
public class BenchmarkController {

    private final MetricsCollector metricsCollector;

    @Value("${grpc.server.port:9090}")
    private int grpcPort;

    @Value("${server.port:8080}")
    private int httpPort;

    // ─────────────────────────────────────────────
    //  GET /api/benchmark/run
    // ─────────────────────────────────────────────

    @GetMapping("/run")
    public ResponseEntity<BenchmarkResultDTO> runBenchmark(
            @RequestParam(defaultValue = "50") int iterations) {

        log.info("[Benchmark] Starting benchmark with {} iterations", iterations);

        // Reset metrics before benchmark so we get clean numbers
        metricsCollector.reset();

        // ── gRPC Benchmark ──────────────────────────────
        BenchmarkResultDTO.ProtocolStats grpcStats = runGrpcBenchmark(iterations);

        // ── REST Benchmark ──────────────────────────────
        BenchmarkResultDTO.ProtocolStats restStats = runRestBenchmark(iterations);

        // ── Build comparison ────────────────────────────
        BenchmarkResultDTO.Comparison comparison = buildComparison(grpcStats, restStats);

        String summary = buildSummary(grpcStats, restStats, comparison);

        BenchmarkResultDTO result = BenchmarkResultDTO.builder()
                .iterations(iterations)
                .grpc(grpcStats)
                .rest(restStats)
                .comparison(comparison)
                .summary(summary)
                .build();

        log.info("[Benchmark] Completed. gRPC avg={}ms, REST avg={}ms",
                String.format("%.2f", grpcStats.getAvgLatencyMs()),
                String.format("%.2f", restStats.getAvgLatencyMs()));

        return ResponseEntity.ok(result);
    }

    // ─────────────────────────────────────────────
    //  GET /api/benchmark/metrics
    // ─────────────────────────────────────────────

    @GetMapping("/metrics")
    public ResponseEntity<Map<String, MetricsCollector.ProtocolSummary>> getMetrics() {
        return ResponseEntity.ok(metricsCollector.getSummary());
    }

    // ─────────────────────────────────────────────
    //  DELETE /api/benchmark/reset
    // ─────────────────────────────────────────────

    @DeleteMapping("/reset")
    public ResponseEntity<Map<String, Object>> resetMetrics() {
        metricsCollector.reset();
        return ResponseEntity.ok(Map.of("success", true, "message", "Metrics reset successfully"));
    }

    // ─────────────────────────────────────────────
    //  gRPC Benchmark
    // ─────────────────────────────────────────────

    private BenchmarkResultDTO.ProtocolStats runGrpcBenchmark(int iterations) {
        ManagedChannel channel = ManagedChannelBuilder
                .forAddress("localhost", grpcPort)
                .usePlaintext()
                .build();

        ProductServiceGrpc.ProductServiceBlockingStub stub =
                ProductServiceGrpc.newBlockingStub(channel);

        List<Long> latencies = new ArrayList<>();
        long totalReqBytes = 0;
        long totalRespBytes = 0;
        int successCount = 0;
        int errorCount = 0;

        log.info("[Benchmark-gRPC] Running {} CRUD cycles...", iterations);
        long benchStart = System.currentTimeMillis();

        for (int i = 0; i < iterations; i++) {
            try {
                // ─ CREATE ─
                long t0 = System.nanoTime();
                CreateProductRequest createReq = CreateProductRequest.newBuilder()
                        .setName("Benchmark Product " + i)
                        .setDescription("Benchmark description for iteration " + i)
                        .setPrice(10.0 + i)
                        .setCategory("BENCHMARK")
                        .build();
                ProductResponse createResp = stub.createProduct(createReq);
                long createLatency = System.nanoTime() - t0;
                latencies.add(createLatency);
                totalReqBytes += createReq.getSerializedSize();
                totalRespBytes += createResp.getSerializedSize();
                successCount++;

                long productId = createResp.getProduct().getId();

                // ─ READ ─
                t0 = System.nanoTime();
                GetProductRequest getReq = GetProductRequest.newBuilder().setId(productId).build();
                ProductResponse getResp = stub.getProduct(getReq);
                latencies.add(System.nanoTime() - t0);
                totalReqBytes += getReq.getSerializedSize();
                totalRespBytes += getResp.getSerializedSize();
                successCount++;

                // ─ UPDATE ─
                t0 = System.nanoTime();
                UpdateProductRequest updateReq = UpdateProductRequest.newBuilder()
                        .setId(productId)
                        .setName("Updated Product " + i)
                        .setDescription("Updated description")
                        .setPrice(20.0 + i)
                        .setCategory("BENCHMARK_UPDATED")
                        .build();
                ProductResponse updateResp = stub.updateProduct(updateReq);
                latencies.add(System.nanoTime() - t0);
                totalReqBytes += updateReq.getSerializedSize();
                totalRespBytes += updateResp.getSerializedSize();
                successCount++;

                // ─ DELETE ─
                t0 = System.nanoTime();
                DeleteProductRequest deleteReq = DeleteProductRequest.newBuilder().setId(productId).build();
                DeleteProductResponse deleteResp = stub.deleteProduct(deleteReq);
                latencies.add(System.nanoTime() - t0);
                totalReqBytes += deleteReq.getSerializedSize();
                totalRespBytes += deleteResp.getSerializedSize();
                successCount++;

            } catch (StatusRuntimeException e) {
                log.warn("[Benchmark-gRPC] Iteration {} failed: {}", i, e.getMessage());
                errorCount++;
            }
        }

        long totalDurationMs = System.currentTimeMillis() - benchStart;

        try {
            channel.shutdown().awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return buildStats("gRPC", latencies, totalReqBytes, totalRespBytes,
                successCount, errorCount, totalDurationMs);
    }

    // ─────────────────────────────────────────────
    //  REST Benchmark
    // ─────────────────────────────────────────────

    private BenchmarkResultDTO.ProtocolStats runRestBenchmark(int iterations) {
        RestTemplate restTemplate = new RestTemplate();
        String baseUrl = "http://localhost:" + httpPort + "/api/products";

        List<Long> latencies = new ArrayList<>();
        long totalReqBytes = 0;
        long totalRespBytes = 0;
        int successCount = 0;
        int errorCount = 0;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        log.info("[Benchmark-REST] Running {} CRUD cycles...", iterations);
        long benchStart = System.currentTimeMillis();

        for (int i = 0; i < iterations; i++) {
            try {
                // ─ CREATE ─
                String createBody = String.format(
                        "{\"name\":\"Benchmark Product %d\",\"description\":\"Benchmark description for iteration %d\",\"price\":%s,\"category\":\"BENCHMARK\"}",
                        i, i, new BigDecimal("10.0").add(BigDecimal.valueOf(i)).toPlainString());

                long t0 = System.nanoTime();
                ResponseEntity<Map> createResp = restTemplate.exchange(
                        baseUrl, HttpMethod.POST,
                        new HttpEntity<>(createBody, headers), Map.class);
                long createLatency = System.nanoTime() - t0;
                latencies.add(createLatency);
                totalReqBytes += createBody.getBytes().length;
                String createRespBody = createResp.getBody() != null ? createResp.getBody().toString() : "";
                totalRespBytes += createRespBody.getBytes().length;
                successCount++;

                Long productId = ((Number) createResp.getBody().get("id")).longValue();

                // ─ READ ─
                t0 = System.nanoTime();
                ResponseEntity<Map> getResp = restTemplate.getForEntity(baseUrl + "/" + productId, Map.class);
                latencies.add(System.nanoTime() - t0);
                totalReqBytes += 0; // GET has no body
                totalRespBytes += getResp.getBody() != null ? getResp.getBody().toString().getBytes().length : 0;
                successCount++;

                // ─ UPDATE ─
                String updateBody = String.format(
                        "{\"name\":\"Updated Product %d\",\"description\":\"Updated description\",\"price\":%s,\"category\":\"BENCHMARK_UPDATED\"}",
                        i, new BigDecimal("20.0").add(BigDecimal.valueOf(i)).toPlainString());

                t0 = System.nanoTime();
                ResponseEntity<Map> updateResp = restTemplate.exchange(
                        baseUrl + "/" + productId, HttpMethod.PUT,
                        new HttpEntity<>(updateBody, headers), Map.class);
                latencies.add(System.nanoTime() - t0);
                totalReqBytes += updateBody.getBytes().length;
                totalRespBytes += updateResp.getBody() != null ? updateResp.getBody().toString().getBytes().length : 0;
                successCount++;

                // ─ DELETE ─
                t0 = System.nanoTime();
                ResponseEntity<Map> deleteResp = restTemplate.exchange(
                        baseUrl + "/" + productId, HttpMethod.DELETE,
                        new HttpEntity<>(headers), Map.class);
                latencies.add(System.nanoTime() - t0);
                totalReqBytes += 0; // DELETE has no body
                totalRespBytes += deleteResp.getBody() != null ? deleteResp.getBody().toString().getBytes().length : 0;
                successCount++;

            } catch (Exception e) {
                log.warn("[Benchmark-REST] Iteration {} failed: {}", i, e.getMessage());
                errorCount++;
            }
        }

        long totalDurationMs = System.currentTimeMillis() - benchStart;

        return buildStats("REST", latencies, totalReqBytes, totalRespBytes,
                successCount, errorCount, totalDurationMs);
    }

    // ─────────────────────────────────────────────
    //  Helpers
    // ─────────────────────────────────────────────

    private BenchmarkResultDTO.ProtocolStats buildStats(
            String protocol, List<Long> latenciesNs,
            long totalReqBytes, long totalRespBytes,
            int successCount, int errorCount, long totalDurationMs) {

        if (latenciesNs.isEmpty()) {
            return BenchmarkResultDTO.ProtocolStats.builder()
                    .protocol(protocol).build();
        }

        List<Double> latenciesMs = latenciesNs.stream()
                .mapToDouble(ns -> ns / 1_000_000.0)
                .sorted()
                .boxed()
                .toList();

        double avg = latenciesMs.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double min = latenciesMs.get(0);
        double max = latenciesMs.get(latenciesMs.size() - 1);
        double p95 = percentile(latenciesMs, 95);
        double p99 = percentile(latenciesMs, 99);

        int totalOps = successCount + errorCount;
        double opsPerSec = totalDurationMs > 0 ? successCount / (totalDurationMs / 1000.0) : 0;

        return BenchmarkResultDTO.ProtocolStats.builder()
                .protocol(protocol)
                .totalOperations(totalOps)
                .avgLatencyMs(round(avg))
                .minLatencyMs(round(min))
                .maxLatencyMs(round(max))
                .p95LatencyMs(round(p95))
                .p99LatencyMs(round(p99))
                .totalDurationMs(totalDurationMs)
                .operationsPerSecond(round(opsPerSec))
                .totalRequestBytes(totalReqBytes)
                .totalResponseBytes(totalRespBytes)
                .avgRequestBytes(round(totalOps > 0 ? (double) totalReqBytes / totalOps : 0))
                .avgResponseBytes(round(totalOps > 0 ? (double) totalRespBytes / totalOps : 0))
                .successCount(successCount)
                .errorCount(errorCount)
                .build();
    }

    private BenchmarkResultDTO.Comparison buildComparison(
            BenchmarkResultDTO.ProtocolStats grpc,
            BenchmarkResultDTO.ProtocolStats rest) {

        double latencyRatio = rest.getAvgLatencyMs() > 0
                ? round(grpc.getAvgLatencyMs() / rest.getAvgLatencyMs() * 100) : 0;
        double throughputRatio = rest.getOperationsPerSecond() > 0
                ? round(grpc.getOperationsPerSecond() / rest.getOperationsPerSecond() * 100) : 0;

        long grpcTotalPayload = grpc.getTotalRequestBytes() + grpc.getTotalResponseBytes();
        long restTotalPayload = rest.getTotalRequestBytes() + rest.getTotalResponseBytes();
        double payloadRatio = restTotalPayload > 0
                ? round((double) grpcTotalPayload / restTotalPayload * 100) : 0;

        Map<String, String> advantages = new LinkedHashMap<>();
        advantages.put("gRPC", "Binary Protocol Buffers serialization (smaller payload)");
        advantages.put("gRPC", "HTTP/2 multiplexing (lower latency under load)");
        advantages.put("gRPC", "Strongly typed contracts via .proto schema");
        advantages.put("gRPC", "Built-in streaming support (unary, server, client, bidirectional)");
        advantages.put("REST", "Human-readable JSON payload (easier to debug)");
        advantages.put("REST", "Universal browser/tool support (curl, Postman, etc.)");
        advantages.put("REST", "Stateless, cacheable responses (CDN-friendly)");

        return BenchmarkResultDTO.Comparison.builder()
                .latencyRatio(latencyRatio)
                .throughputRatio(throughputRatio)
                .payloadSizeRatio(payloadRatio)
                .fasterProtocol(grpc.getAvgLatencyMs() <= rest.getAvgLatencyMs() ? "gRPC" : "REST")
                .higherThroughputProtocol(grpc.getOperationsPerSecond() >= rest.getOperationsPerSecond() ? "gRPC" : "REST")
                .smallerPayloadProtocol(grpcTotalPayload <= restTotalPayload ? "gRPC" : "REST")
                .advantages(advantages)
                .build();
    }

    private String buildSummary(BenchmarkResultDTO.ProtocolStats grpc,
                                BenchmarkResultDTO.ProtocolStats rest,
                                BenchmarkResultDTO.Comparison comparison) {
        return String.format(
                "Benchmark complete. gRPC avg latency: %.2fms vs REST: %.2fms. " +
                "gRPC latency is %.1f%% of REST latency. " +
                "Faster protocol: %s. Higher throughput: %s (%.0f ops/s vs %.0f ops/s). " +
                "Smaller payload: %s (%.0f%% of REST payload size).",
                grpc.getAvgLatencyMs(), rest.getAvgLatencyMs(),
                comparison.getLatencyRatio(),
                comparison.getFasterProtocol(),
                comparison.getHigherThroughputProtocol(),
                grpc.getOperationsPerSecond(), rest.getOperationsPerSecond(),
                comparison.getSmallerPayloadProtocol(),
                comparison.getPayloadSizeRatio());
    }

    private double percentile(List<Double> sorted, int pct) {
        if (sorted.isEmpty()) return 0.0;
        int index = (int) Math.ceil(pct / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(index, sorted.size() - 1)));
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
