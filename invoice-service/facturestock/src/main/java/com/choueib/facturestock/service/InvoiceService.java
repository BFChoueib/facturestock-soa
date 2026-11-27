package com.choueib.facturestock.service;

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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final ProductRepository productRepository;

    public InvoiceService(InvoiceRepository invoiceRepository,
                          ClientRepository clientRepository,
                          ProductRepository productRepository) {
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.productRepository = productRepository;
    }

    // @Transactional = if anything fails, NOTHING is saved (no half-done invoice)
    @Transactional
    public Invoice create(InvoiceRequest request) {
        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Client not found"));

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "An invoice needs at least one line");
        }

        Invoice invoice = new Invoice();
        invoice.setClient(client);
        invoice.setDate(LocalDate.now());

        BigDecimal total = BigDecimal.ZERO;

        for (InvoiceRequest.LineRequest l : request.lines()) {
            Product product = productRepository.findById(l.productId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Product not found: " + l.productId()));

            if (l.quantity() <= 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Quantity must be greater than 0");
            }
            if (product.getStock() < l.quantity()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Not enough stock for " + product.getName());
            }

            // The stock decreases here
            product.setStock(product.getStock() - l.quantity());
            productRepository.save(product);

            InvoiceLine line = new InvoiceLine();
            line.setProduct(product);
            line.setQuantity(l.quantity());
            line.setUnitPrice(product.getPrice());
            invoice.getLines().add(line);

            total = total.add(product.getPrice().multiply(BigDecimal.valueOf(l.quantity())));
        }

        invoice.setTotal(total);
        Invoice saved = invoiceRepository.save(invoice);
        saved.setNumber(String.format("INV-%05d", saved.getId()));
        return invoiceRepository.save(saved);
    }
}