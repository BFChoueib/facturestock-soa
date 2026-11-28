package com.choueib.tax.config;

import com.choueib.tax.model.TaxRate;
import com.choueib.tax.repository.TaxRateRepository;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final TaxRateRepository repository;

    public DataInitializer(TaxRateRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() == 0) {
            repository.saveAll(List.of(
                    new TaxRate("STANDARD", new BigDecimal("0.1900")),
                    new TaxRate("INTERMEDIATE", new BigDecimal("0.1300")),
                    new TaxRate("REDUCED", new BigDecimal("0.0700")),
                    new TaxRate("EXEMPT", new BigDecimal("0.0000"))));
            log.info("Default tax rates inserted");
        }
    }
}