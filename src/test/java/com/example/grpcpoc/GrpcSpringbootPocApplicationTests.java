package com.example.grpcpoc;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class GrpcSpringbootPocApplicationTests {

    @Test
    void contextLoads() {
        // Verifies that the Spring application context starts successfully
        // with both gRPC server (port 9090) and REST server (port 8080)
    }
}
