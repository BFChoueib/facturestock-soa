package com.choueib.stock.service;

/** Business error, independent from gRPC. The gRPC layer converts it to a status code. */
public class StockException extends RuntimeException {

    public enum Kind { NOT_FOUND, INSUFFICIENT_STOCK, INVALID }

    private final Kind kind;

    private StockException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }

    public static StockException notFound(long productId) {
        return new StockException(Kind.NOT_FOUND, "No stock record for product " + productId);
    }

    public static StockException insufficient(long productId, int requested, int available) {
        return new StockException(Kind.INSUFFICIENT_STOCK, "Not enough stock for product "
                + productId + ": requested " + requested + ", available " + available);
    }

    public static StockException invalid(String message) {
        return new StockException(Kind.INVALID, message);
    }
}