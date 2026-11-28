package com.choueib.facturestock.client;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * The remote service answered and said NO for a business reason (not enough stock,
 * unknown product...). Never retried, not counted as a failure by the circuit breaker.
 */
public class DownstreamRefusedException extends ResponseStatusException {

    public DownstreamRefusedException(HttpStatus status, String message) {
        super(status, message);
    }
}