package com.choueib.tax.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.choueib.tax.model.TaxRate;
import com.choueib.tax.repository.TaxRateRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaxCalculationServiceTest {

    @Mock
    private TaxRateRepository repository;

    private TaxCalculationService service;

    @BeforeEach
    void setUp() {
        service = new TaxCalculationService(repository, new BigDecimal("1.000"));
    }

    private static TaxRate rate(String category, String value) {
        return new TaxRate(category, new BigDecimal(value));
    }

    @Test
    void computes_taxes_totals_and_stamp_duty() {
        when(repository.findById("STANDARD")).thenReturn(Optional.of(rate("STANDARD", "0.1900")));
        when(repository.findById("REDUCED")).thenReturn(Optional.of(rate("REDUCED", "0.0700")));

        TaxCalculationService.Result result = service.compute(List.of(
                new TaxCalculationService.Input("Laptop", new BigDecimal("100.000"), "STANDARD"),
                new TaxCalculationService.Input("Book", new BigDecimal("50.000"), "REDUCED")));

        assertThat(result.lines().get(0).taxAmount()).isEqualByComparingTo("19.000");
        assertThat(result.lines().get(1).taxAmount()).isEqualByComparingTo("3.500");
        assertThat(result.totalExcludingTax()).isEqualByComparingTo("150.000");
        assertThat(result.totalTax()).isEqualByComparingTo("22.500");
        assertThat(result.stampDuty()).isEqualByComparingTo("1.000");
        assertThat(result.totalIncludingTax()).isEqualByComparingTo("173.500");
    }

    @Test
    void a_missing_category_means_standard_rate() {
        when(repository.findById("STANDARD")).thenReturn(Optional.of(rate("STANDARD", "0.1900")));

        TaxCalculationService.Result result = service.compute(List.of(
                new TaxCalculationService.Input("Chair", new BigDecimal("200.000"), null)));

        assertThat(result.lines().get(0).category()).isEqualTo("STANDARD");
        assertThat(result.totalTax()).isEqualByComparingTo("38.000");
    }

    @Test
    void an_unknown_category_is_a_fault() {
        when(repository.findById("XYZ")).thenReturn(Optional.empty());

        assertThrows(UnknownTaxCategoryException.class, () -> service.compute(List.of(
                new TaxCalculationService.Input("Thing", new BigDecimal("10"), "XYZ"))));
    }

    @Test
    void an_empty_request_is_a_fault() {
        assertThrows(InvalidTaxRequestException.class, () -> service.compute(List.of()));
    }

    @Test
    void a_negative_amount_is_a_fault() {
        assertThrows(InvalidTaxRequestException.class, () -> service.compute(List.of(
                new TaxCalculationService.Input("Thing", new BigDecimal("-5"), "STANDARD"))));
    }
}