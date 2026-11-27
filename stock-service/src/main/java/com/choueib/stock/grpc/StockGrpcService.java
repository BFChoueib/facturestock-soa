package com.choueib.stock.grpc;

import com.choueib.stock.model.StockEntry;
import com.choueib.stock.service.StockException;
import com.choueib.stock.service.StockLevelService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.List;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@GrpcService
public class StockGrpcService extends StockServiceGrpc.StockServiceImplBase {

    private static final Logger log = LoggerFactory.getLogger(StockGrpcService.class);

    private final StockLevelService service;

    public StockGrpcService(StockLevelService service) {
        this.service = service;
    }

    @Override
    public void getStock(GetStockRequest request, StreamObserver<StockLevel> observer) {
        call(observer, () -> {
            observer.onNext(toLevel(service.get(request.getProductId())));
            observer.onCompleted();
        });
    }

    @Override
    public void setStock(SetStockRequest request, StreamObserver<StockLevel> observer) {
        call(observer, () -> {
            observer.onNext(toLevel(service.set(request.getProductId(), request.getQuantity())));
            observer.onCompleted();
        });
    }

    @Override
    public void reserveStock(ReserveStockRequest request,
                             StreamObserver<ReserveStockResponse> observer) {
        call(observer, () -> {
            log.info("ReserveStock reference={} items={}", request.getReference(), request.getItemsCount());
            observer.onNext(toResponse(service.reserve(toLines(request))));
            observer.onCompleted();
        });
    }

    @Override
    public void releaseStock(ReserveStockRequest request,
                             StreamObserver<ReserveStockResponse> observer) {
        call(observer, () -> {
            log.info("ReleaseStock reference={} items={}", request.getReference(), request.getItemsCount());
            observer.onNext(toResponse(service.release(toLines(request))));
            observer.onCompleted();
        });
    }

    // Server streaming: one message per product
    @Override
    public void streamStockLevels(StreamStockLevelsRequest request,
                                  StreamObserver<StockLevel> observer) {
        call(observer, () -> {
            for (StockEntry entry : service.list(request.getLowStockOnly(), request.getThreshold())) {
                observer.onNext(toLevel(entry));
            }
            observer.onCompleted();
        });
    }

    // Runs the action and converts business errors to gRPC status codes
    private void call(StreamObserver<?> observer, Runnable action) {
        try {
            action.run();
        } catch (StockException e) {
            log.warn("Stock request refused: {} ({})", e.getMessage(), e.getKind());
            observer.onError(statusOf(e).withDescription(e.getMessage()).asRuntimeException());
        } catch (RuntimeException e) {
            log.error("Unexpected error in stock service", e);
            observer.onError(Status.INTERNAL.withDescription("Internal error").asRuntimeException());
        }
    }

    private static Status statusOf(StockException e) {
        return switch (e.getKind()) {
            case NOT_FOUND -> Status.NOT_FOUND;
            case INSUFFICIENT_STOCK -> Status.FAILED_PRECONDITION;
            case INVALID -> Status.INVALID_ARGUMENT;
        };
    }

    private static StockLevel toLevel(StockEntry entry) {
        return StockLevel.newBuilder()
                .setProductId(entry.getProductId())
                .setQuantity(entry.getQuantity())
                .build();
    }

    private static ReserveStockResponse toResponse(List<StockEntry> entries) {
        ReserveStockResponse.Builder builder = ReserveStockResponse.newBuilder();
        entries.forEach(entry -> builder.addRemaining(toLevel(entry)));
        return builder.build();
    }

    private static List<StockLevelService.Line> toLines(ReserveStockRequest request) {
        return request.getItemsList().stream()
                .map(item -> new StockLevelService.Line(item.getProductId(), item.getQuantity()))
                .toList();
    }
}