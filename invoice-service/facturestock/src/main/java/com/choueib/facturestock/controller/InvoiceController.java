package com.choueib.facturestock.controller;

import com.choueib.facturestock.dto.InvoiceRequest;
import com.choueib.facturestock.model.Invoice;
import com.choueib.facturestock.repository.InvoiceRepository;
import com.choueib.facturestock.service.InvoiceService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    private final InvoiceService service;
    private final InvoiceRepository repository;

    public InvoiceController(InvoiceService service, InvoiceRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @GetMapping
    public List<Invoice> getAll() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    public Invoice getOne(@PathVariable Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping
    public Invoice create(@RequestBody InvoiceRequest request) {
        return service.create(request);
    }
}