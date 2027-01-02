package com.example.moneymanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class AuthValidatorTest {
    @Test
    public void validatesNamesAndEmails() {
        assertNotNull(AuthValidator.validateName(""));
        assertNotNull(AuthValidator.validateName("A"));
        assertNull(AuthValidator.validateName("Bashanta Pokharel"));

        assertNotNull(AuthValidator.validateEmail(""));
        assertNotNull(AuthValidator.validateEmail("invalid-email"));
        assertNotNull(AuthValidator.validateEmail("user@domain"));
        assertNull(AuthValidator.validateEmail("User.Name+1@Example.COM"));
        assertEquals("user@example.com", AuthValidator.normalizeEmail("  User@Example.com "));
    }

    @Test
    public void validatesDobAddressAndNidNumber() {
        assertNotNull(AuthValidator.validateDob(""));
        assertNotNull(AuthValidator.validateDob("15-05-2000"));
        assertNotNull(AuthValidator.validateDob("2000-02-30"));
        assertNotNull(AuthValidator.validateDob("1890-01-01"));
        assertNotNull(AuthValidator.validateDob("2999-01-01"));
        assertNull(AuthValidator.validateDob("2001-05-15"));

        assertNotNull(AuthValidator.validateAddress(""));
        assertNotNull(AuthValidator.validateAddress("AB"));
        assertNull(AuthValidator.validateAddress("Pokhara-8, Kaski"));
        assertEquals("pokhara-8, kaski", AuthValidator.normalizeAddress("  Pokhara-8,   Kaski "));

        assertNotNull(AuthValidator.validateNidNumber(""));
        assertNotNull(AuthValidator.validateNidNumber("1234"));
        assertNotNull(AuthValidator.validateNidNumber("12345@678"));
        assertNull(AuthValidator.validateNidNumber("312-456-7890"));
        assertEquals("3124567890", AuthValidator.normalizeNid("312-456 7890"));
    }

    @Test
    public void validatesPasswordRulesAndStrength() {
        assertNotNull(AuthValidator.validatePassword(""));
        assertNotNull(AuthValidator.validatePassword("short1A"));
        assertNotNull(AuthValidator.validatePassword("alllowercase1"));
        assertNotNull(AuthValidator.validatePassword("ALLUPPERCASE1"));
        assertNotNull(AuthValidator.validatePassword("NoDigitsHere"));
        assertNull(AuthValidator.validatePassword("SecurePass1"));

        assertTrue(AuthValidator.passwordStrengthScore("abc") <= 1);
        assertEquals(4, AuthValidator.passwordStrengthScore("StrongPass123!"));

        assertNotNull(AuthValidator.validateConfirmPassword("SecurePass1", "Different1"));
        assertNull(AuthValidator.validateConfirmPassword("SecurePass1", "SecurePass1"));
    }
}
