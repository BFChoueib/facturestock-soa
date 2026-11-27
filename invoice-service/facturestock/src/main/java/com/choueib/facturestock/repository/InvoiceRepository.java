package com.choueib.facturestock.repository;

import com.choueib.facturestock.model.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
}