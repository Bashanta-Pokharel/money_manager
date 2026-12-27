package com.example.moneymanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class MonthlyBudgetTest {
    @Test public void calculatesIncomeBasedLimits() {
        assertEquals(800000, MonthlyBudget.percentageLimit(1000000, 80));
        assertEquals(900000, MonthlyBudget.percentageLimit(1000000, 90));
        assertEquals(0, MonthlyBudget.percentageLimit(0, 80));
        assertEquals(80, MonthlyBudget.percentageLimit(101, 80));
        assertEquals(Long.MAX_VALUE, MonthlyBudget.percentageLimit(Long.MAX_VALUE, 100));
    }
    @Test public void warningAndValidation() {
        assertEquals("Within limit", MonthlyBudget.status(7900, 10000, 80));
        assertEquals("Approaching limit", MonthlyBudget.status(8000, 10000, 80));
        assertEquals("Within limit", MonthlyBudget.status(8000, 10000, 90));
        assertEquals("Limit reached", MonthlyBudget.status(10000, 10000, 90));
        assertEquals("Over limit", MonthlyBudget.status(10001, 10000, 90));
        assertEquals(90, MonthlyBudget.parsePercent("90"));
        for (String invalid : new String[]{"0", "101", "abc", "80.5", ""}) {
            try { MonthlyBudget.parsePercent(invalid); fail(); }
            catch (IllegalArgumentException expected) {}
        }
    }
}
