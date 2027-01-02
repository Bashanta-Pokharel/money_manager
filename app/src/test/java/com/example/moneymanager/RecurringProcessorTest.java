package com.example.moneymanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class RecurringProcessorTest {
    @Test
    public void advancesDatesAcrossFrequencies() {
        assertEquals("2026-12-30", RecurringProcessor.advanceDate("2026-12-29", RecurringTransaction.FREQ_DAILY));
        assertEquals("2027-01-01", RecurringProcessor.advanceDate("2026-12-31", RecurringTransaction.FREQ_DAILY));
        assertEquals("2027-01-05", RecurringProcessor.advanceDate("2026-12-29", RecurringTransaction.FREQ_WEEKLY));
        assertEquals("2027-01-29", RecurringProcessor.advanceDate("2026-12-29", RecurringTransaction.FREQ_MONTHLY));
        assertEquals("2027-12-29", RecurringProcessor.advanceDate("2026-12-29", RecurringTransaction.FREQ_YEARLY));
    }
}
