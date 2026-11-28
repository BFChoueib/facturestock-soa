package com.choueib.tax.service;

import com.choueib.tax.model.TaxRate;
import com.choueib.tax.repository.TaxRateRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaxCalculationService {

    public static final String DEFAULT_CATEGORY = "STANDARD";

    public record Input(String description, BigDecimal amount, String category) {
    }

    public record Output(String description, BigDecimal amountExcludingTax, String category,
                         BigDecimal rate, BigDecimal taxAmount) {
    }

    public record Result(List<Output> lines, BigDecimal totalExcludingTax, BigDecimal totalTax,
                         BigDecimal stampDuty, BigDecimal totalIncludingTax) {
    }

    private final TaxRateRepository repository;
    private final BigDecimal stampDuty;

    public TaxCalculationService(TaxRateRepository repository,
                                 @Value("${tax.stamp-duty:1.000}") BigDecimal stampDuty) {
        this.repository = repository;
        this.stampDuty = stampDuty.setScale(3, RoundingMode.HALF_UP);
    }

    @Transactional(readOnly = true)
    public Result compute(List<Input> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new InvalidTaxRequestException("at least one line is required");
        }

        List<Output> outputs = new ArrayList<>();
        BigDecimal totalExcluding = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        for (Input input : inputs) {
            if (input.amount() == null || input.amount().signum() < 0) {
                throw new InvalidTaxRequestException("amount must be 0 or more");
            }
            String category = (input.category() == null || input.category().isBlank())
                    ? DEFAULT_CATEGORY
                    : input.category().trim().toUpperCase();
            TaxRate rate = repository.findById(category)
                    .orElseThrow(() -> new UnknownTaxCategoryException(category));

            BigDecimal amount = input.amount().setScale(3, RoundingMode.HALF_UP);
            BigDecimal tax = amount.multiply(rate.getRate()).setScale(3, RoundingMode.HALF_UP);

            outputs.add(new Output(input.description(), amount, category, rate.getRate(), tax));
            totalExcluding = totalExcluding.add(amount);
            totalTax = totalTax.add(tax);
        }

        BigDecimal totalIncluding = totalExcluding.add(totalTax).add(stampDuty);
        return new Result(outputs, totalExcluding, totalTax, stampDuty, totalIncluding);
    }
}