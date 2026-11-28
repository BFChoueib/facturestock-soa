package com.choueib.tax.service;

import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Simulated tax-authority check: only the FORMAT of the tax id is verified. */
@Component
public class TaxIdValidator {

    // 7 digits + control letter (never I, O or U), optionally followed by /A/M/000
    private static final Pattern FORMAT =
            Pattern.compile("^\\d{7}[A-HJ-NP-TV-Z](/[A-Z]/[A-Z]/\\d{3})?$");

    public record Result(String taxId, boolean valid, String message) {
    }

    public Result validate(String taxId) {
        if (taxId == null || taxId.isBlank()) {
            throw new InvalidTaxRequestException("taxId is required");
        }
        String clean = taxId.trim().toUpperCase();
        if (FORMAT.matcher(clean).matches()) {
            return new Result(clean, true, "Tax id format is valid");
        }
        return new Result(clean, false,
                "Invalid format: expected 7 digits followed by a control letter, "
                        + "optionally followed by /A/M/000");
    }
}