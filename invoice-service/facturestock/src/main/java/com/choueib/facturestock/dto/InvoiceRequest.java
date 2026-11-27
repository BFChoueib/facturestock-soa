package com.choueib.facturestock.dto;

import java.util.List;

public record InvoiceRequest(Long clientId, List<LineRequest> lines) {

    public record LineRequest(Long productId, int quantity) {
    }
}