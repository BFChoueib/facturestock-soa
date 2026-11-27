package com.choueib.stock.service;

import com.choueib.stock.model.StockEntry;
import com.choueib.stock.repository.StockEntryRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockLevelService {

    public record Line(long productId, int quantity) {
    }

    private final StockEntryRepository repository;

    public StockLevelService(StockEntryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public StockEntry get(long productId) {
        return repository.findById(productId)
                .orElseThrow(() -> StockException.notFound(productId));
    }

    @Transactional
    public StockEntry set(long productId, int quantity) {
        if (productId <= 0) {
            throw StockException.invalid("productId must be positive");
        }
        if (quantity < 0) {
            throw StockException.invalid("quantity must be 0 or more");
        }
        StockEntry entry = repository.findById(productId)
                .orElseGet(() -> new StockEntry(productId, 0));
        entry.setQuantity(quantity);
        return repository.save(entry);
    }

    /** Removes the quantities of all lines, or nothing at all if one line cannot be served. */
    @Transactional
    public List<StockEntry> reserve(List<Line> lines) {
        Map<Long, Integer> wanted = merge(lines);
        Map<Long, StockEntry> entries = lockEntries(wanted);

        // 1) check everything first
        wanted.forEach((id, qty) -> {
            int available = entries.get(id).getQuantity();
            if (available < qty) {
                throw StockException.insufficient(id, qty, available);
            }
        });
        // 2) then change
        wanted.forEach((id, qty) -> {
            StockEntry entry = entries.get(id);
            entry.setQuantity(entry.getQuantity() - qty);
        });
        return repository.saveAll(wanted.keySet().stream().map(entries::get).toList());
    }

    /** Gives quantities back (used when an invoice could not be saved after the reservation). */
    @Transactional
    public List<StockEntry> release(List<Line> lines) {
        Map<Long, Integer> given = merge(lines);
        Map<Long, StockEntry> entries = lockEntries(given);

        given.forEach((id, qty) -> {
            StockEntry entry = entries.get(id);
            entry.setQuantity(entry.getQuantity() + qty);
        });
        return repository.saveAll(given.keySet().stream().map(entries::get).toList());
    }

    @Transactional(readOnly = true)
    public List<StockEntry> list(boolean lowStockOnly, int threshold) {
        return lowStockOnly
                ? repository.findByQuantityLessThanEqualOrderByProductIdAsc(threshold)
                : repository.findAllByOrderByProductIdAsc();
    }

    // Validates the lines and adds up the quantities when a product appears twice
    private Map<Long, Integer> merge(List<Line> lines) {
        if (lines == null || lines.isEmpty()) {
            throw StockException.invalid("at least one item is required");
        }
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (Line line : lines) {
            if (line.productId() <= 0) {
                throw StockException.invalid("productId must be positive");
            }
            if (line.quantity() <= 0) {
                throw StockException.invalid("quantity must be greater than 0");
            }
            merged.merge(line.productId(), line.quantity(), Integer::sum);
        }
        return merged;
    }

    private Map<Long, StockEntry> lockEntries(Map<Long, Integer> wanted) {
        Map<Long, StockEntry> entries = repository.findAllForUpdate(wanted.keySet()).stream()
                .collect(Collectors.toMap(StockEntry::getProductId, Function.identity()));
        for (Long id : wanted.keySet()) {
            if (!entries.containsKey(id)) {
                throw StockException.notFound(id);
            }
        }
        return entries;
    }
}
