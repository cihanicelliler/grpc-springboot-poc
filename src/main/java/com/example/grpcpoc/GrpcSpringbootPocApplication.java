package com.example.grpcpoc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the gRPC vs HTTP/REST comparison POC.
 *
 * Ports:
 *   HTTP/REST → 8080  (Spring MVC)
 *   gRPC      → 9090  (Netty via net.devh grpc-spring-boot-starter)
 */
@SpringBootApplication
public class GrpcSpringbootPocApplication {

    public static void main(String[] args) {
        SpringApplication.run(GrpcSpringbootPocApplication.class, args);
    }
}
