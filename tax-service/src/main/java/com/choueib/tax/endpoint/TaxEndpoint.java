package com.choueib.tax.endpoint;

import com.choueib.tax.config.WebServiceConfig;
import com.choueib.tax.service.TaxCalculationService;
import com.choueib.tax.service.TaxIdValidator;
import com.choueib.tax.ws.ComputeTaxRequest;
import com.choueib.tax.ws.ComputeTaxResponse;
import com.choueib.tax.ws.TaxedLine;
import com.choueib.tax.ws.ValidateTaxIdRequest;
import com.choueib.tax.ws.ValidateTaxIdResponse;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

@Endpoint
public class TaxEndpoint {

    private static final Logger log = LoggerFactory.getLogger(TaxEndpoint.class);

    private final TaxIdValidator validator;
    private final TaxCalculationService calculation;

    public TaxEndpoint(TaxIdValidator validator, TaxCalculationService calculation) {
        this.validator = validator;
        this.calculation = calculation;
    }

    @PayloadRoot(namespace = WebServiceConfig.NAMESPACE, localPart = "ValidateTaxIdRequest")
    @ResponsePayload
    public ValidateTaxIdResponse validateTaxId(@RequestPayload ValidateTaxIdRequest request) {
        log.info("SOAP ValidateTaxId taxId={}", request.getTaxId());
        TaxIdValidator.Result result = validator.validate(request.getTaxId());

        ValidateTaxIdResponse response = new ValidateTaxIdResponse();
        response.setTaxId(result.taxId());
        response.setValid(result.valid());
        response.setMessage(result.message());
        return response;
    }

    @PayloadRoot(namespace = WebServiceConfig.NAMESPACE, localPart = "ComputeTaxRequest")
    @ResponsePayload
    public ComputeTaxResponse computeTax(@RequestPayload ComputeTaxRequest request) {
        log.info("SOAP ComputeTax lines={}", request.getLine().size());
        List<TaxCalculationService.Input> inputs = request.getLine().stream()
                .map(l -> new TaxCalculationService.Input(
                        l.getDescription(), l.getAmount(), l.getCategory()))
                .toList();
        TaxCalculationService.Result result = calculation.compute(inputs);

        ComputeTaxResponse response = new ComputeTaxResponse();
        for (TaxCalculationService.Output o : result.lines()) {
            TaxedLine line = new TaxedLine();
            line.setDescription(o.description());
            line.setAmountExcludingTax(o.amountExcludingTax());
            line.setCategory(o.category());
            line.setRate(o.rate());
            line.setTaxAmount(o.taxAmount());
            response.getLine().add(line);
        }
        response.setTotalExcludingTax(result.totalExcludingTax());
        response.setTotalTax(result.totalTax());
        response.setStampDuty(result.stampDuty());
        response.setTotalIncludingTax(result.totalIncludingTax());
        return response;
    }
}