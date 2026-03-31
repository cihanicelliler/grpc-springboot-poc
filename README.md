# gRPC vs HTTP/REST — Spring Boot Comparison POC

A production-quality proof-of-concept that implements the same **CRUD API** over both **gRPC** and **HTTP/REST** in a single Spring Boot application, then measures and compares their performance with real metrics.

---

## Table of Contents

1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Tech Stack](#tech-stack)
4. [Project Structure](#project-structure)
5. [Getting Started](#getting-started)
6. [API Reference — REST](#api-reference--rest)
7. [API Reference — gRPC](#api-reference--grpc)
8. [Benchmark & Metrics](#benchmark--metrics)
9. [Metrics Explained](#metrics-explained)
10. [Expected Results](#expected-results)
11. [gRPC vs REST — When to Use What](#grpc-vs-rest--when-to-use-what)
12. [Useful URLs](#useful-urls)

---

## Overview

This POC answers the question: **"How does gRPC compare to HTTP/REST in a Spring Boot application?"**

Both protocols expose the exact same `Product` CRUD functionality:

| Operation | REST Endpoint | gRPC Method |
|-----------|--------------|-------------|
| Create | `POST /api/products` | `ProductService/CreateProduct` |
| Read (one) | `GET /api/products/{id}` | `ProductService/GetProduct` |
| Read (all) | `GET /api/products` | `ProductService/GetAllProducts` |
| Update | `PUT /api/products/{id}` | `ProductService/UpdateProduct` |
| Delete | `DELETE /api/products/{id}` | `ProductService/DeleteProduct` |

A dedicated `/api/benchmark/run` endpoint executes **N CRUD cycles** on each protocol and returns a **JSON comparison report** covering latency, throughput, and payload size.

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                  Spring Boot Application                     │
│                                                             │
│  ┌─────────────────────┐    ┌─────────────────────────────┐ │
│  │   HTTP/REST Layer   │    │       gRPC Layer            │ │
│  │   (port 8080)       │    │       (port 9090)           │ │
│  │                     │    │                             │ │
│  │ ProductRestController│   │ ProductGrpcService          │ │
│  │ RestMetricsInterceptor   │ GrpcMetricsInterceptor      │ │
│  └────────┬────────────┘    └───────────┬─────────────────┘ │
│           │                             │                    │
│           └──────────┬──────────────────┘                   │
│                      ▼                                       │
│              ┌───────────────┐                              │
│              │ ProductService│  <- Business logic           │
│              └───────┬───────┘                              │
│                      ▼                                       │
│              ┌───────────────┐                              │
│              │ProductRepository│ <- Spring Data JPA         │
│              └───────┬───────┘                              │
│                      ▼                                       │
│              ┌───────────────┐                              │
│              │  H2 Database  │  <- In-memory               │
│              └───────────────┘                              │
│                                                             │
│  ┌──────────────────────────────────────────────────────┐  │
│  │ MetricsCollector — captures latency, bytes per call  │  │
│  └──────────────────────────────────────────────────────┘  │
│                                                             │
│  ┌──────────────────────────────────────────────────────┐  │
│  │ BenchmarkController (/api/benchmark/run)             │  │
│  │  -> Runs N CRUD cycles on both protocols             │  │
│  │  -> Returns side-by-side comparison JSON             │  │
│  └──────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
```

### Data Flow

```
Client
  |
  |-- HTTP/REST --> RestMetricsInterceptor --> ProductRestController
  |                        |                         |
  |                        v                         v
  |                  MetricsCollector <------ ProductService --> H2
  |
  |-- gRPC -------> GrpcMetricsInterceptor --> ProductGrpcService
                           |                         |
                           v                         v
                     MetricsCollector <------ ProductService --> H2
```

---

## Tech Stack

| Technology | Version | Role |
|-----------|---------|------|
| **Spring Boot** | 3.2.3 | Application framework |
| **Spring Web (MVC)** | 3.2.3 | HTTP/REST layer |
| **Spring Data JPA** | 3.2.3 | Database ORM |
| **Spring Actuator** | 3.2.3 | Metrics exposure |
| **net.devh grpc-spring-boot-starter** | 3.1.0 | gRPC server/client integration |
| **gRPC (io.grpc)** | 1.62.2 | gRPC framework (Netty transport) |
| **Protocol Buffers** | 3.25.3 | Binary serialization for gRPC |
| **H2 Database** | runtime | In-memory relational DB |
| **Micrometer** | bundled | Metrics collection |
| **Lombok** | latest | Boilerplate reduction |
| **Java** | 17 | Language version |

---

## Project Structure

```
grpc-springboot-poc/
├── pom.xml                                          # Maven build (+ protobuf code gen plugin)
├── README.md
└── src/
    ├── main/
    │   ├── java/com/example/grpcpoc/
    │   │   ├── GrpcSpringbootPocApplication.java    # @SpringBootApplication entry point
    │   │   ├── config/
    │   │   │   └── WebMvcConfig.java                # Registers REST metrics interceptor
    │   │   ├── domain/
    │   │   │   └── Product.java                     # JPA entity (@Entity)
    │   │   ├── dto/
    │   │   │   ├── ProductDTO.java                  # REST request/response DTO
    │   │   │   └── BenchmarkResultDTO.java          # Benchmark comparison result
    │   │   ├── repository/
    │   │   │   └── ProductRepository.java           # Spring Data JPA repository
    │   │   ├── service/
    │   │   │   └── ProductService.java              # Business logic (shared by REST + gRPC)
    │   │   ├── grpc/
    │   │   │   ├── ProductGrpcService.java          # @GrpcService — implements proto stubs
    │   │   │   └── GrpcMetricsInterceptor.java      # @GrpcGlobalServerInterceptor
    │   │   ├── rest/
    │   │   │   ├── ProductRestController.java       # @RestController /api/products
    │   │   │   └── RestMetricsInterceptor.java      # HandlerInterceptor
    │   │   ├── metrics/
    │   │   │   └── MetricsCollector.java            # In-memory thread-safe metrics store
    │   │   └── benchmark/
    │   │       └── BenchmarkController.java         # /api/benchmark/* endpoints
    │   ├── proto/
    │   │   └── product.proto                        # Protobuf schema (code generated on build)
    │   └── resources/
    │       └── application.yml                      # App configuration
    └── test/
        ├── java/com/example/grpcpoc/
        │   └── GrpcSpringbootPocApplicationTests.java
        └── resources/
            └── application-test.yml                 # Test config (random ports)
```

---

## Getting Started

### Prerequisites

- Java 17+
- Maven 3.8+
- (Optional) `grpcurl` for command-line gRPC testing

### Build & Run

```bash
# Clone the repository
git clone https://github.com/cihanicelliler/grpc-springboot-poc.git
cd grpc-springboot-poc

# Build (generates protobuf Java classes automatically)
mvn clean package -DskipTests

# Run
mvn spring-boot:run
```

The application starts two servers:
- **HTTP/REST** -> `http://localhost:8080`
- **gRPC**      -> `localhost:9090`

---

## API Reference — REST

Base URL: `http://localhost:8080/api/products`

### Create Product
```http
POST /api/products
Content-Type: application/json

{
  "name": "MacBook Pro",
  "description": "Apple M3 chip, 16GB RAM",
  "price": 2499.99,
  "category": "Electronics"
}
```

**Response `201 Created`:**
```json
{
  "id": 1,
  "name": "MacBook Pro",
  "description": "Apple M3 chip, 16GB RAM",
  "price": 2499.99,
  "category": "Electronics",
  "createdAt": "2026-03-31T10:00:00"
}
```

### Get Product
```http
GET /api/products/1
```

### Get All Products
```http
GET /api/products
```

**Response `200 OK`:**
```json
{
  "success": true,
  "count": 3,
  "products": [ ... ]
}
```

### Update Product
```http
PUT /api/products/1
Content-Type: application/json

{
  "name": "MacBook Pro M3 Max",
  "price": 3499.99
}
```

### Delete Product
```http
DELETE /api/products/1
```

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Product with id 1 deleted successfully"
}
```

---

## API Reference — gRPC

**Proto file:** `src/main/proto/product.proto`
**Server:** `localhost:9090` (plaintext / no TLS in dev mode)

### Using grpcurl

```bash
# Install grpcurl: https://github.com/fullstorydev/grpcurl

# List services (server reflection is enabled)
grpcurl -plaintext localhost:9090 list

# CreateProduct
grpcurl -plaintext -d '{
  "name": "MacBook Pro",
  "description": "Apple M3 chip",
  "price": 2499.99,
  "category": "Electronics"
}' localhost:9090 product.ProductService/CreateProduct

# GetProduct
grpcurl -plaintext -d '{"id": 1}' \
  localhost:9090 product.ProductService/GetProduct

# GetAllProducts
grpcurl -plaintext -d '{}' \
  localhost:9090 product.ProductService/GetAllProducts

# UpdateProduct
grpcurl -plaintext -d '{
  "id": 1,
  "name": "MacBook Pro M3 Max",
  "price": 3499.99,
  "category": "Electronics"
}' localhost:9090 product.ProductService/UpdateProduct

# DeleteProduct
grpcurl -plaintext -d '{"id": 1}' \
  localhost:9090 product.ProductService/DeleteProduct
```

### Proto Service Definition

```protobuf
service ProductService {
  rpc CreateProduct  (CreateProductRequest)   returns (ProductResponse);
  rpc GetProduct     (GetProductRequest)      returns (ProductResponse);
  rpc GetAllProducts (GetAllProductsRequest)  returns (ProductListResponse);
  rpc UpdateProduct  (UpdateProductRequest)   returns (ProductResponse);
  rpc DeleteProduct  (DeleteProductRequest)   returns (DeleteProductResponse);
}
```

---

## Benchmark & Metrics

### Run a Benchmark

```bash
# Run 50 complete CRUD cycles (create + read + update + delete) on each protocol
curl "http://localhost:8080/api/benchmark/run?iterations=50"
```

**Sample Response:**
```json
{
  "iterations": 50,
  "grpc": {
    "protocol": "gRPC",
    "totalOperations": 200,
    "avgLatencyMs": 1.23,
    "minLatencyMs": 0.45,
    "maxLatencyMs": 8.12,
    "p95LatencyMs": 3.21,
    "p99LatencyMs": 6.54,
    "totalDurationMs": 312,
    "operationsPerSecond": 641.02,
    "totalRequestBytes": 4820,
    "totalResponseBytes": 9640,
    "avgRequestBytes": 24.10,
    "avgResponseBytes": 48.20,
    "successCount": 200,
    "errorCount": 0
  },
  "rest": {
    "protocol": "REST",
    "totalOperations": 200,
    "avgLatencyMs": 4.87,
    "minLatencyMs": 1.23,
    "maxLatencyMs": 24.56,
    "p95LatencyMs": 12.34,
    "p99LatencyMs": 20.11,
    "totalDurationMs": 1234,
    "operationsPerSecond": 162.08,
    "totalRequestBytes": 21400,
    "totalResponseBytes": 38200,
    "avgRequestBytes": 107.0,
    "avgResponseBytes": 191.0,
    "successCount": 200,
    "errorCount": 0
  },
  "comparison": {
    "latencyRatio": 25.26,
    "throughputRatio": 395.51,
    "payloadSizeRatio": 20.28,
    "fasterProtocol": "gRPC",
    "higherThroughputProtocol": "gRPC",
    "smallerPayloadProtocol": "gRPC"
  },
  "summary": "Benchmark complete. gRPC avg latency: 1.23ms vs REST: 4.87ms. gRPC latency is 25.3% of REST latency. Faster protocol: gRPC."
}
```

### View Accumulated Metrics

```bash
# See all calls recorded since startup (or last reset)
curl "http://localhost:8080/api/benchmark/metrics"
```

### Reset Metrics

```bash
curl -X DELETE "http://localhost:8080/api/benchmark/reset"
```

---

## Metrics Explained

### What is Measured

| Metric | Description | How Captured |
|--------|-------------|-------------|
| **Latency (avg/min/max)** | Time from request received to response sent | `System.nanoTime()` delta in interceptors |
| **P95 / P99 Latency** | 95th / 99th percentile latency | Sorted list percentile calculation |
| **Operations/sec** | Throughput — ops completed per second | `successCount / totalDurationSeconds` |
| **Request Bytes** | Serialized request payload size | `msg.getSerializedSize()` (gRPC) / `Content-Length` (REST) |
| **Response Bytes** | Serialized response payload size | Same as above |
| **latencyRatio** | `gRPC avg latency / REST avg latency * 100` | < 100% means gRPC is faster |
| **throughputRatio** | `gRPC ops/s / REST ops/s * 100` | > 100% means gRPC has higher throughput |
| **payloadSizeRatio** | `gRPC total bytes / REST total bytes * 100` | < 100% means gRPC uses less bandwidth |

### How Interceptors Work

**gRPC — `GrpcMetricsInterceptor` (ServerInterceptor)**

```
interceptCall() {
  startNs = System.nanoTime()

  onMessage(request)    -> reqBytes += request.getSerializedSize()
  sendMessage(response) -> respBytes += response.getSerializedSize()
  close(status)         -> latency = nanoTime() - startNs
                           metricsCollector.recordCall("GRPC", method, latency, reqBytes, respBytes)
}
```

**REST — `RestMetricsInterceptor` (HandlerInterceptor)**

```
preHandle()       -> request.setAttribute("startNs", System.nanoTime())
afterCompletion() -> latency = nanoTime() - request.getAttribute("startNs")
                    reqBytes  = request.getContentLength()
                    respBytes = response.getHeader("Content-Length")
                    metricsCollector.recordCall("REST", method+uri, latency, reqBytes, respBytes)
```

---

## Expected Results

In typical localhost benchmarks with this POC:

| Metric | gRPC | REST/HTTP | gRPC advantage |
|--------|------|-----------|---------------|
| **Avg Latency** | ~1-3 ms | ~3-8 ms | **2-4x faster** |
| **P99 Latency** | ~5-10 ms | ~15-30 ms | **3x lower tail latency** |
| **Payload Size** | ~20-50 B | ~100-250 B | **4-6x smaller** |
| **Throughput** | ~400-700 ops/s | ~100-200 ops/s | **3-4x higher** |

> **Note:** Results vary by machine, JVM warmup state, and data size. The first benchmark run includes JVM warmup overhead. Run 2-3 times for stable numbers.

### Why is gRPC Faster?

1. **Binary Protocol Buffers** — Binary encoding is 3-10x smaller than JSON text
2. **HTTP/2** — Multiplexed connections, header compression (HPACK), no head-of-line blocking
3. **Connection reuse** — HTTP/2 long-lived connections vs HTTP/1.1 connection overhead
4. **No JSON parsing** — Protobuf deserialization is significantly faster than JSON parsing
5. **Strongly-typed** — No runtime type coercion or reflection-heavy deserialization

---

## gRPC vs REST — When to Use What

### Choose gRPC when:
- **Internal microservice communication** — services you control on both ends
- **High-performance, low-latency** requirements (realtime, trading, gaming)
- **Large data volume** — binary encoding significantly reduces bandwidth
- **Streaming** — server-push, client-streaming, or bidirectional streaming needed
- **Strongly-typed contracts** — enforced schema evolution with backward compatibility
- **Polyglot environments** — auto-generated clients for Go, Python, Node.js, Kotlin, etc.

### Choose REST when:
- **Public APIs** — browsers, mobile apps, third-party consumers
- **Human readability** — debugging, logging, inspection with standard tools (curl, Postman)
- **Caching** — HTTP/1.1 caching with CDNs and reverse proxies
- **Simplicity** — team unfamiliar with protobuf or no code generation toolchain
- **Browser clients** — native gRPC is not supported in browsers without gRPC-Web proxy

---

## Useful URLs

| URL | Description |
|-----|-------------|
| `http://localhost:8080/api/products` | REST API base |
| `localhost:9090` | gRPC server (plaintext) |
| `http://localhost:8080/api/benchmark/run?iterations=50` | Run benchmark |
| `http://localhost:8080/api/benchmark/metrics` | View accumulated metrics |
| `http://localhost:8080/api/benchmark/reset` (DELETE) | Reset metrics |
| `http://localhost:8080/h2-console` | H2 database web console (JDBC URL: `jdbc:h2:mem:testdb`, user: `sa`) |
| `http://localhost:8080/actuator/health` | Health check |
| `http://localhost:8080/actuator/metrics` | Micrometer metrics |
| `http://localhost:8080/actuator/metrics/http.server.requests` | HTTP request metrics |

---

## License

MIT License — see [LICENSE](LICENSE) file.
