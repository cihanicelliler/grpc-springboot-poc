package com.example.grpcpoc.grpc;

import com.example.grpcpoc.domain.Product;
import com.example.grpcpoc.dto.ProductDTO;
import com.example.grpcpoc.proto.*;
import com.example.grpcpoc.service.ProductService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * gRPC service implementation for ProductService.
 *
 * Extends the auto-generated stub base class and delegates
 * business logic to {@link ProductService}.
 *
 * Registered as a gRPC service via @GrpcService (net.devh starter).
 * Listens on the port configured in application.yml (grpc.server.port=9090).
 */
@GrpcService
@RequiredArgsConstructor
@Slf4j
public class ProductGrpcService extends ProductServiceGrpc.ProductServiceImplBase {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final ProductService productService;

    // ─────────────────────────────────────────────
    //  CreateProduct
    // ─────────────────────────────────────────────

    @Override
    public void createProduct(CreateProductRequest request,
                              StreamObserver<ProductResponse> responseObserver) {
        try {
            log.info("[gRPC] CreateProduct — name={}, category={}", request.getName(), request.getCategory());

            ProductDTO dto = ProductDTO.builder()
                    .name(request.getName())
                    .description(request.getDescription())
                    .price(BigDecimal.valueOf(request.getPrice()))
                    .category(request.getCategory())
                    .build();

            Product saved = productService.create(dto);

            responseObserver.onNext(ProductResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Product created successfully")
                    .setProduct(toProto(saved))
                    .build());
            responseObserver.onCompleted();

        } catch (Exception e) {
            log.error("[gRPC] CreateProduct failed", e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        }
    }

    // ─────────────────────────────────────────────
    //  GetProduct
    // ─────────────────────────────────────────────

    @Override
    public void getProduct(GetProductRequest request,
                           StreamObserver<ProductResponse> responseObserver) {
        try {
            log.info("[gRPC] GetProduct — id={}", request.getId());

            Product product = productService.findById(request.getId());

            responseObserver.onNext(ProductResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Product retrieved successfully")
                    .setProduct(toProto(product))
                    .build());
            responseObserver.onCompleted();

        } catch (NoSuchElementException e) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("[gRPC] GetProduct failed", e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        }
    }

    // ─────────────────────────────────────────────
    //  GetAllProducts
    // ─────────────────────────────────────────────

    @Override
    public void getAllProducts(GetAllProductsRequest request,
                               StreamObserver<ProductListResponse> responseObserver) {
        try {
            log.info("[gRPC] GetAllProducts");

            List<Product> products = productService.findAll();

            ProductListResponse.Builder builder = ProductListResponse.newBuilder()
                    .setSuccess(true)
                    .setCount(products.size());

            products.forEach(p -> builder.addProducts(toProto(p)));

            responseObserver.onNext(builder.build());
            responseObserver.onCompleted();

        } catch (Exception e) {
            log.error("[gRPC] GetAllProducts failed", e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        }
    }

    // ─────────────────────────────────────────────
    //  UpdateProduct
    // ─────────────────────────────────────────────

    @Override
    public void updateProduct(UpdateProductRequest request,
                              StreamObserver<ProductResponse> responseObserver) {
        try {
            log.info("[gRPC] UpdateProduct — id={}", request.getId());

            ProductDTO dto = ProductDTO.builder()
                    .name(request.getName())
                    .description(request.getDescription())
                    .price(BigDecimal.valueOf(request.getPrice()))
                    .category(request.getCategory())
                    .build();

            Product updated = productService.update(request.getId(), dto);

            responseObserver.onNext(ProductResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Product updated successfully")
                    .setProduct(toProto(updated))
                    .build());
            responseObserver.onCompleted();

        } catch (NoSuchElementException e) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("[gRPC] UpdateProduct failed", e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        }
    }

    // ─────────────────────────────────────────────
    //  DeleteProduct
    // ─────────────────────────────────────────────

    @Override
    public void deleteProduct(DeleteProductRequest request,
                              StreamObserver<DeleteProductResponse> responseObserver) {
        try {
            log.info("[gRPC] DeleteProduct — id={}", request.getId());

            productService.delete(request.getId());

            responseObserver.onNext(DeleteProductResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Product with id " + request.getId() + " deleted successfully")
                    .build());
            responseObserver.onCompleted();

        } catch (NoSuchElementException e) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("[gRPC] DeleteProduct failed", e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription(e.getMessage())
                    .asRuntimeException());
        }
    }

    // ─────────────────────────────────────────────
    //  Helper: JPA Product → Proto Product
    // ─────────────────────────────────────────────

    private com.example.grpcpoc.proto.Product toProto(Product p) {
        return com.example.grpcpoc.proto.Product.newBuilder()
                .setId(p.getId())
                .setName(p.getName())
                .setDescription(p.getDescription() != null ? p.getDescription() : "")
                .setPrice(p.getPrice().doubleValue())
                .setCategory(p.getCategory())
                .setCreatedAt(p.getCreatedAt() != null ? p.getCreatedAt().format(FORMATTER) : "")
                .build();
    }
}
