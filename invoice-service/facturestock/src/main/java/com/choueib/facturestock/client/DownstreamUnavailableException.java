package com.choueib.facturestock.client;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Final answer (HTTP 503) when a remote service cannot be reached even after the retries. */
public class DownstreamUnavailableException extends ResponseStatusException {

    public DownstreamUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}