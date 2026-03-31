package com.example.grpcpoc.grpc;

import com.example.grpcpoc.metrics.MetricsCollector;
import io.grpc.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor;

/**
 * gRPC server-side interceptor that measures:
 *   - Call latency (nanoseconds)
 *   - Serialized request size (bytes)
 *   - Serialized response size (bytes)
 *
 * Registered globally via @GrpcGlobalServerInterceptor — applies to every RPC.
 */
@GrpcGlobalServerInterceptor
@RequiredArgsConstructor
@Slf4j
public class GrpcMetricsInterceptor implements ServerInterceptor {

    private final MetricsCollector metricsCollector;

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {

        final long startNs = System.nanoTime();
        final String methodName = call.getMethodDescriptor().getFullMethodName();
        final int[] reqBytes = {0};
        final int[] respBytes = {0};
        final boolean[] success = {false};

        // Wrap the server call to intercept sendMessage (captures response size)
        ServerCall<ReqT, RespT> wrappedCall = new ForwardingServerCall.SimpleForwardingServerCall<>(call) {
            @Override
            public void sendMessage(RespT message) {
                if (message instanceof com.google.protobuf.MessageLite msg) {
                    respBytes[0] += msg.getSerializedSize();
                }
                super.sendMessage(message);
            }

            @Override
            public void close(Status status, Metadata trailers) {
                success[0] = status.isOk();
                long latencyNs = System.nanoTime() - startNs;
                metricsCollector.recordCall("GRPC", methodName, latencyNs,
                        reqBytes[0], respBytes[0], success[0]);
                log.debug("[gRPC] {} | latency={}ms | req={}B | resp={}B | status={}",
                        methodName,
                        String.format("%.2f", latencyNs / 1_000_000.0),
                        reqBytes[0], respBytes[0], status.getCode());
                super.close(status, trailers);
            }
        };

        // Wrap the listener to intercept onMessage (captures request size)
        ServerCall.Listener<ReqT> listener = next.startCall(wrappedCall, headers);

        return new ForwardingServerCallListener.SimpleForwardingServerCallListener<>(listener) {
            @Override
            public void onMessage(ReqT message) {
                if (message instanceof com.google.protobuf.MessageLite msg) {
                    reqBytes[0] += msg.getSerializedSize();
                }
                super.onMessage(message);
            }
        };
    }
}
