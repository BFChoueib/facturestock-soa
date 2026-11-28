package com.choueib.facturestock.client;

import com.choueib.facturestock.tax.ws.ComputeTaxRequest;
import com.choueib.facturestock.tax.ws.ComputeTaxResponse;
import com.choueib.facturestock.tax.ws.TaxableLine;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import javax.xml.namespace.QName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;

/**
 * SOAP client of tax-service (WebServiceTemplate).
 * Fallback when the service is down: the tax is computed locally with the standard rate,
 * so invoicing continues in degraded mode.
 */
@Component
public class TaxClient {

    private static final Logger log = LoggerFactory.getLogger(TaxClient.class);

    public record Line(String description, BigDecimal amount, String category) {
    }

    public record Result(BigDecimal totalExcludingTax, BigDecimal totalTax,
                         BigDecimal stampDuty, BigDecimal totalIncludingTax, boolean degraded) {
    }

    private final WebServiceTemplate template;
    private final String uri;
    private final BigDecimal fallbackRate;
    private final BigDecimal fallbackStampDuty;

    public TaxClient(WebServiceTemplate taxWebServiceTemplate,
                     @Value("${tax.soap.uri:http://localhost:8082/ws}") String uri,
                     @Value("${tax.fallback.rate:0.19}") BigDecimal fallbackRate,
                     @Value("${tax.fallback.stamp-duty:1.000}") BigDecimal fallbackStampDuty) {
        this.template = taxWebServiceTemplate;
        this.uri = uri;
        this.fallbackRate = fallbackRate;
        this.fallbackStampDuty = fallbackStampDuty.setScale(3, RoundingMode.HALF_UP);
    }

    @Retry(name = "tax", fallbackMethod = "computeFallback")
    @CircuitBreaker(name = "tax")
    public Result compute(List<Line> lines) {
        ComputeTaxRequest request = new ComputeTaxRequest();
        for (Line line : lines) {
            TaxableLine taxable = new TaxableLine();
            taxable.setDescription(line.description());
            taxable.setAmount(line.amount());
            taxable.setCategory(line.category());
            request.getLine().add(taxable);
        }
        try {
            ComputeTaxResponse response = (ComputeTaxResponse) template.marshalSendAndReceive(uri, request);
            return new Result(response.getTotalExcludingTax(), response.getTotalTax(),
                    response.getStampDuty(), response.getTotalIncludingTax(), false);
        } catch (SoapFaultClientException e) {
            QName code = e.getSoapFault().getFaultCode();
            String local = code == null ? "" : code.getLocalPart();
            if ("Client".equals(local) || "Sender".equals(local)) {
                // the tax service refused our request: a business error, not an outage
                throw new DownstreamRefusedException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Tax service refused the request: " + e.getFaultStringOrReason());
            }
            throw new DownstreamCallException("Tax service returned a server fault", e);
        } catch (RuntimeException e) {
            throw new DownstreamCallException("Tax service call failed: " + e.getMessage(), e);
        }
    }

    private Result computeFallback(List<Line> lines, Throwable t) {
        if (t instanceof DownstreamRefusedException refused) {
            throw refused;
        }
        log.warn("Tax service unavailable ({}). DEGRADED MODE: standard rate {} computed locally",
                t.toString(), fallbackRate);
        BigDecimal subtotal = lines.stream()
                .map(l -> l.amount().setScale(3, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal tax = subtotal.multiply(fallbackRate).setScale(3, RoundingMode.HALF_UP);
        return new Result(subtotal, tax, fallbackStampDuty,
                subtotal.add(tax).add(fallbackStampDuty), true);
    }
}