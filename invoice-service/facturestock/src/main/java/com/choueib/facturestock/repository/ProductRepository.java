package com.choueib.facturestock.repository;

import com.choueib.facturestock.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
}