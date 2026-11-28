package com.choueib.tax.service;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

/** Becomes a SOAP Fault with faultcode Client (the caller sent a bad request). */
@SoapFault(faultCode = FaultCode.CLIENT)
public class InvalidTaxRequestException extends RuntimeException {

    public InvalidTaxRequestException(String message) {
        super("INVALID_REQUEST: " + message);
    }
}