package com.choueib.tax.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TaxIdValidatorTest {

    private final TaxIdValidator validator = new TaxIdValidator();

    @ParameterizedTest
    @ValueSource(strings = {"1234567A", "1234567a", "1234567A/A/M/000", " 7654321Z "})
    void accepts_a_valid_format(String taxId) {
        assertTrue(validator.validate(taxId).valid());
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "1234567", "1234567I", "1234567O", "1234567U",
            "ABCDEFGH", "1234567A/X"})
    void rejects_a_wrong_format(String taxId) {
        assertFalse(validator.validate(taxId).valid());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void a_blank_tax_id_is_a_fault(String taxId) {
        assertThrows(InvalidTaxRequestException.class, () -> validator.validate(taxId));
    }

    @Test
    void cleans_the_tax_id_before_answering() {
        assertEquals("7654321Z", validator.validate(" 7654321z ").taxId());
    }
}