package com.example.moneymanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class MoneyTest {
    @Test public void parsesAndFormatsPaisa() {
        assertEquals(132500, Money.parse("1325"));
        assertEquals(101, Money.parse("1.01"));
        assertEquals("Rs. 1,325.00", Money.format(132500));
    }
    @Test public void rejectsInvalidAmounts() {
        for (String value : new String[]{"", "0", "-2", "1.234", "abc", "999999999999999999999"}) {
            try { Money.parse(value); fail(value); } catch (IllegalArgumentException expected) {}
        }
    }
}
