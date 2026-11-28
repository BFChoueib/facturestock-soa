package com.choueib.facturestock.service;

import com.choueib.facturestock.client.StockClient;
import com.choueib.facturestock.client.TaxClient;
import com.choueib.facturestock.dto.InvoiceRequest;
import com.choueib.facturestock.model.Client;
import com.choueib.facturestock.model.Invoice;
import com.choueib.facturestock.model.InvoiceLine;
import com.choueib.facturestock.model.Product;
import com.choueib.facturestock.repository.ClientRepository;
import com.choueib.facturestock.repository.InvoiceRepository;
import com.choueib.facturestock.repository.ProductRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvoiceService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final ProductRepository productRepository;
    private final StockClient stockClient;
    private final TaxClient taxClient;
    private final TransactionTemplate transactionTemplate;

    public InvoiceService(InvoiceRepository invoiceRepository,
                          ClientRepository clientRepository,
                          ProductRepository productRepository,
                          StockClient stockClient,
                          TaxClient taxClient,
                          TransactionTemplate transactionTemplate) {
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.productRepository = productRepository;
        this.stockClient = stockClient;
        this.taxClient = taxClient;
        this.transactionTemplate = transactionTemplate;
    }

    // No database transaction around the remote calls on purpose: only the saving is transactional.
    public Invoice create(InvoiceRequest request) {
        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found"));

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "An invoice needs at least one line");
        }

        // 1) read the products and prepare the amounts
        List<StockClient.Item> stockItems = new ArrayList<>();
        List<TaxClient.Line> taxLines = new ArrayList<>();
        for (InvoiceRequest.LineRequest l : request.lines()) {
            Product product = productRepository.findById(l.productId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Product not found: " + l.productId()));
            if (l.quantity() <= 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Quantity must be greater than 0");
            }
            stockItems.add(new StockClient.Item(product.getId(), l.quantity()));
            BigDecimal amount = product.getPrice().multiply(BigDecimal.valueOf(l.quantity()));
            taxLines.add(new TaxClient.Line(product.getName(), amount, "STANDARD"));
        }

        // 2) taxes: SOAP call to tax-service (fallback = local computation)
        TaxClient.Result tax = taxClient.compute(taxLines);
        if (tax.degraded()) {
            log.warn("Invoice for client {} computed in DEGRADED tax mode", client.getId());
        }

        // 3) stock: gRPC call to stock-service (all or nothing)
        String reference = "client-" + client.getId();
        stockClient.reserve(reference, stockItems);

        // 4) save; if saving fails, give the stock back (compensation)
        try {
            return transactionTemplate.execute(status -> persist(request, tax));
        } catch (RuntimeException e) {
            log.error("Invoice could not be saved, releasing the stock", e);
            stockClient.release(reference, stockItems);
            throw e;
        }
    }

    private Invoice persist(InvoiceRequest request, TaxClient.Result tax) {
        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found"));

        Invoice invoice = new Invoice();
        invoice.setClient(client);
        invoice.setDate(LocalDate.now());

        for (InvoiceRequest.LineRequest l : request.lines()) {
            Product product = productRepository.findById(l.productId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Product not found: " + l.productId()));
            InvoiceLine line = new InvoiceLine();
            line.setProduct(product);
            line.setQuantity(l.quantity());
            line.setUnitPrice(product.getPrice());
            invoice.getLines().add(line);
        }

        // the total now includes the taxes and the stamp duty
        invoice.setTotal(tax.totalIncludingTax());
        Invoice saved = invoiceRepository.save(invoice);
        saved.setNumber(String.format("INV-%05d", saved.getId()));
        return invoiceRepository.save(saved);
    }
}