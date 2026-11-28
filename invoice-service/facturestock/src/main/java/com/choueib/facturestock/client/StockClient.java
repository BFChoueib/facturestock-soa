package com.choueib.facturestock.client;

import com.choueib.stock.grpc.ReserveStockRequest;
import com.choueib.stock.grpc.SetStockRequest;
import com.choueib.stock.grpc.StockItem;
import com.choueib.stock.grpc.StockLevel;
import com.choueib.stock.grpc.StockServiceGrpc;
import com.choueib.stock.grpc.StreamStockLevelsRequest;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * gRPC client of stock-service.
 * Every call has a DEADLINE. Order of protection: Retry( CircuitBreaker( call ) ),
 * and the fallback method runs when the retries are exhausted or the circuit is open.
 */
@Component
public class StockClient {

    private static final Logger log = LoggerFactory.getLogger(StockClient.class);

    public record Item(long productId, int quantity) {
    }

    @GrpcClient("stock")
    private StockServiceGrpc.StockServiceBlockingStub stub;

    private final long deadlineMs;

    public StockClient(@Value("${stock.grpc.deadline-ms:2000}") long deadlineMs) {
        this.deadlineMs = deadlineMs;
    }

    @Retry(name = "stock", fallbackMethod = "failFallback")
    @CircuitBreaker(name = "stock")
    public void reserve(String reference, List<Item> items) {
        try {
            withDeadline().reserveStock(toRequest(reference, items));
        } catch (StatusRuntimeException e) {
            throw translate(e);
        }
    }

    /** Compensation: gives the quantities back. Failure is logged, never thrown. */
    @Retry(name = "stock", fallbackMethod = "releaseFallback")
    @CircuitBreaker(name = "stock")
    public void release(String reference, List<Item> items) {
        try {
            withDeadline().releaseStock(toRequest(reference, items));
        } catch (StatusRuntimeException e) {
            throw translate(e);
        }
    }

    @Retry(name = "stock", fallbackMethod = "setFallback")
    @CircuitBreaker(name = "stock")
    public void set(long productId, int quantity) {
        try {
            withDeadline().setStock(SetStockRequest.newBuilder()
                    .setProductId(productId).setQuantity(quantity).build());
        } catch (StatusRuntimeException e) {
            throw translate(e);
        }
    }

    /** Uses the server-streaming RPC: one message per product. */
    @Retry(name = "stock", fallbackMethod = "levelsFallback")
    @CircuitBreaker(name = "stock")
    public Map<Long, Integer> levels() {
        Map<Long, Integer> result = new HashMap<>();
        try {
            Iterator<StockLevel> stream = withDeadline().streamStockLevels(
                    StreamStockLevelsRequest.newBuilder().setLowStockOnly(false).build());
            while (stream.hasNext()) {
                StockLevel level = stream.next();
                result.put(level.getProductId(), level.getQuantity());
            }
        } catch (StatusRuntimeException e) {
            throw translate(e);
        }
        return result;
    }

    // ---------- fallbacks ----------

    private void failFallback(String reference, List<Item> items, Throwable t) {
        throw finalError(t);
    }

    private void releaseFallback(String reference, List<Item> items, Throwable t) {
        log.error("COMPENSATION FAILED: stock for {} {} could not be released: {}",
                reference, items, t.toString());
    }

    private void setFallback(long productId, int quantity, Throwable t) {
        throw finalError(t);
    }

    private Map<Long, Integer> levelsFallback(Throwable t) {
        throw finalError(t);
    }

    private RuntimeException finalError(Throwable t) {
        if (t instanceof DownstreamRefusedException refused) {
            return refused;
        }
        log.warn("Stock service unavailable: {}", t.toString());
        return new DownstreamUnavailableException(
                "Stock service is temporarily unavailable, please try again later");
    }

    // ---------- helpers ----------

    private StockServiceGrpc.StockServiceBlockingStub withDeadline() {
        return stub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS);
    }

    private static ReserveStockRequest toRequest(String reference, List<Item> items) {
        ReserveStockRequest.Builder builder = ReserveStockRequest.newBuilder().setReference(reference);
        items.forEach(i -> builder.addItems(
                StockItem.newBuilder().setProductId(i.productId()).setQuantity(i.quantity())));
        return builder.build();
    }

    // gRPC status -> business refusal (no retry) or technical failure (retry)
    private static RuntimeException translate(StatusRuntimeException e) {
        Status status = e.getStatus();
        String description = status.getDescription() != null
                ? status.getDescription() : status.getCode().name();
        return switch (status.getCode()) {
            case NOT_FOUND -> new DownstreamRefusedException(HttpStatus.NOT_FOUND, description);
            case FAILED_PRECONDITION -> new DownstreamRefusedException(HttpStatus.CONFLICT, description);
            case INVALID_ARGUMENT -> new DownstreamRefusedException(HttpStatus.BAD_REQUEST, description);
            default -> new DownstreamCallException("Stock service call failed: " + status.getCode(), e);
        };
    }
}