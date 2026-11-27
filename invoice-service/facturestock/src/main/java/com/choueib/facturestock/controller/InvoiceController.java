package com.choueib.facturestock.controller;

import com.choueib.facturestock.dto.InvoiceRequest;
import com.choueib.facturestock.model.Invoice;
import com.choueib.facturestock.repository.InvoiceRepository;
import com.choueib.facturestock.service.InvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/invoices")
@Tag(name = "Invoices", description = "Create and read invoices")
public class InvoiceController {

    private final InvoiceService service;
    private final InvoiceRepository repository;

    public InvoiceController(InvoiceService service, InvoiceRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @GetMapping
    @Operation(summary = "List all invoices")
    public List<Invoice> getAll() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one invoice by id (404 if it does not exist)")
    public Invoice getOne(@PathVariable Long id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Invoice " + id + " not found"));
    }

    @PostMapping
    @Operation(summary = "Create an invoice (201 + Location header, 400 if invalid)")
    public ResponseEntity<Invoice> create(@Valid @RequestBody InvoiceRequest request) {
        Invoice saved = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(saved.getId()).toUri();
        return ResponseEntity.created(location).body(saved);
    }
}