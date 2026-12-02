package com.choueib.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.choueib.stock.model.StockEntry;
import com.choueib.stock.repository.StockEntryRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests of the stock business rules. No database, no gRPC: the repository is a mock. */
@ExtendWith(MockitoExtension.class)
class StockLevelServiceTest {

    @Mock
    private StockEntryRepository repository;

    @InjectMocks
    private StockLevelService service;

    @Test
    void reserve_removes_the_requested_quantity() {
        StockEntry entry = new StockEntry(1L, 10);
        when(repository.findAllForUpdate(any())).thenReturn(List.of(entry));
        when(repository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        List<StockEntry> result = service.reserve(List.of(new StockLevelService.Line(1L, 3)));

        assertThat(result).hasSize(1);
        assertEquals(7, result.get(0).getQuantity());
    }

    @Test
    void reserve_refuses_when_stock_is_not_enough_and_changes_nothing() {
        StockEntry entry = new StockEntry(1L, 2);
        when(repository.findAllForUpdate(any())).thenReturn(List.of(entry));

        StockException e = assertThrows(StockException.class,
                () -> service.reserve(List.of(new StockLevelService.Line(1L, 5))));

        assertEquals(StockException.Kind.INSUFFICIENT_STOCK, e.getKind());
        assertEquals(2, entry.getQuantity());
        verify(repository, never()).saveAll(any());
    }

    @Test
    void reserve_is_all_or_nothing_across_several_products() {
        StockEntry first = new StockEntry(1L, 10);
        StockEntry second = new StockEntry(2L, 1);
        when(repository.findAllForUpdate(any())).thenReturn(List.of(first, second));

        assertThrows(StockException.class, () -> service.reserve(List.of(
                new StockLevelService.Line(1L, 3),
                new StockLevelService.Line(2L, 5))));

        assertEquals(10, first.getQuantity());   // the first product was NOT touched
        assertEquals(1, second.getQuantity());
        verify(repository, never()).saveAll(any());
    }

    @Test
    void reserve_adds_up_the_same_product_appearing_twice() {
        StockEntry entry = new StockEntry(1L, 10);
        when(repository.findAllForUpdate(any())).thenReturn(List.of(entry));
        when(repository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        List<StockEntry> result = service.reserve(List.of(
                new StockLevelService.Line(1L, 2),
                new StockLevelService.Line(1L, 3)));

        assertEquals(5, result.get(0).getQuantity());
    }

    @Test
    void reserve_unknown_product_is_not_found() {
        when(repository.findAllForUpdate(any())).thenReturn(List.of());

        StockException e = assertThrows(StockException.class,
                () -> service.reserve(List.of(new StockLevelService.Line(99L, 1))));

        assertEquals(StockException.Kind.NOT_FOUND, e.getKind());
    }

    @Test
    void reserve_without_items_is_invalid() {
        StockException e = assertThrows(StockException.class, () -> service.reserve(List.of()));

        assertEquals(StockException.Kind.INVALID, e.getKind());
    }

    @Test
    void release_gives_the_quantity_back() {
        StockEntry entry = new StockEntry(1L, 7);
        when(repository.findAllForUpdate(any())).thenReturn(List.of(entry));
        when(repository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        List<StockEntry> result = service.release(List.of(new StockLevelService.Line(1L, 3)));

        assertEquals(10, result.get(0).getQuantity());
    }

    @Test
    void set_with_a_negative_quantity_is_invalid() {
        StockException e = assertThrows(StockException.class, () -> service.set(1L, -1));

        assertEquals(StockException.Kind.INVALID, e.getKind());
    }
}