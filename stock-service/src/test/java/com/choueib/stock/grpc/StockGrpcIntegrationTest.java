package com.choueib.stock.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration test of the gRPC service: real Spring context, real PostgreSQL (Testcontainers),
 * real gRPC calls (in-process transport). Each test uses its own product ids.
 */
@SpringBootTest(properties = {
        "grpc.server.inProcessName=test",
        "grpc.server.port=-1",
        "grpc.client.inProcess.address=in-process:test",
        "spring.datasource.password=unused"
})
@Testcontainers
@DirtiesContext
class StockGrpcIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @GrpcClient("inProcess")
    private StockServiceGrpc.StockServiceBlockingStub stub;

    private void setStock(long productId, int quantity) {
        stub.setStock(SetStockRequest.newBuilder()
                .setProductId(productId).setQuantity(quantity).build());
    }

    private int getStock(long productId) {
        return stub.getStock(GetStockRequest.newBuilder().setProductId(productId).build())
                .getQuantity();
    }

    private static ReserveStockRequest request(long... idAndQuantityPairs) {
        ReserveStockRequest.Builder builder = ReserveStockRequest.newBuilder().setReference("test");
        for (int i = 0; i < idAndQuantityPairs.length; i += 2) {
            builder.addItems(StockItem.newBuilder()
                    .setProductId(idAndQuantityPairs[i])
                    .setQuantity((int) idAndQuantityPairs[i + 1]));
        }
        return builder.build();
    }

    private static Status.Code statusOf(Runnable call) {
        try {
            call.run();
        } catch (StatusRuntimeException e) {
            return e.getStatus().getCode();
        }
        return Status.Code.OK;
    }

    @Test
    void set_then_get_returns_the_quantity() {
        setStock(101, 10);

        assertThat(getStock(101)).isEqualTo(10);
    }

    @Test
    void get_unknown_product_is_NOT_FOUND() {
        Status.Code code = statusOf(() -> getStock(99999));

        assertThat(code).isEqualTo(Status.Code.NOT_FOUND);
    }

    @Test
    void reserve_reduces_the_stock() {
        setStock(201, 10);

        ReserveStockResponse response = stub.reserveStock(request(201, 3));

        assertThat(response.getRemaining(0).getQuantity()).isEqualTo(7);
        assertThat(getStock(201)).isEqualTo(7);
    }

    @Test
    void reserve_more_than_available_is_FAILED_PRECONDITION_and_changes_nothing() {
        setStock(202, 5);
        setStock(203, 1);

        Status.Code code = statusOf(() -> stub.reserveStock(request(202, 2, 203, 5)));

        assertThat(code).isEqualTo(Status.Code.FAILED_PRECONDITION);
        assertThat(getStock(202)).isEqualTo(5);   // all or nothing
        assertThat(getStock(203)).isEqualTo(1);
    }

    @Test
    void reserve_without_items_is_INVALID_ARGUMENT() {
        Status.Code code = statusOf(() -> stub.reserveStock(request()));

        assertThat(code).isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void release_gives_the_quantity_back() {
        setStock(204, 10);
        stub.reserveStock(request(204, 4));

        stub.releaseStock(request(204, 4));

        assertThat(getStock(204)).isEqualTo(10);
    }

    @Test
    void streaming_sends_one_message_per_product() {
        setStock(301, 50);
        setStock(302, 60);

        Iterator<StockLevel> stream = stub.streamStockLevels(
                StreamStockLevelsRequest.newBuilder().setLowStockOnly(false).build());
        List<Long> ids = new ArrayList<>();
        stream.forEachRemaining(level -> ids.add(level.getProductId()));

        assertThat(ids).contains(301L, 302L);
    }

    @Test
    void streaming_can_keep_only_low_stock_products() {
        setStock(401, 1);
        setStock(402, 100);

        Iterator<StockLevel> stream = stub.streamStockLevels(StreamStockLevelsRequest.newBuilder()
                .setLowStockOnly(true).setThreshold(5).build());
        List<Long> ids = new ArrayList<>();
        stream.forEachRemaining(level -> ids.add(level.getProductId()));

        assertThat(ids).contains(401L).doesNotContain(402L);
    }
}