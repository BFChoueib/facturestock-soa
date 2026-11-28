package com.choueib.facturestock.client;

/**
 * Technical failure of a remote call (service down, timeout, server error).
 * It is retried and counted by the circuit breaker.
 */
public class DownstreamCallException extends RuntimeException {

    public DownstreamCallException(String message) {
        super(message);
    }

    public DownstreamCallException(String message, Throwable cause) {
        super(message, cause);
    }
}