package com.choueib.tax.service;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

/** Becomes a SOAP Fault with faultcode Client. */
@SoapFault(faultCode = FaultCode.CLIENT)
public class UnknownTaxCategoryException extends RuntimeException {

    public UnknownTaxCategoryException(String category) {
        super("UNKNOWN_TAX_CATEGORY: '" + category + "' is not a known tax category");
    }
}