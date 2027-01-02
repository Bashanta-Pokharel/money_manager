package com.example.moneymanager;

import org.junit.Test;
import static org.junit.Assert.*;

public class PasswordHasherTest {
    @Test
    public void hashesWithUniqueSaltAndVerifies() {
        String salt1 = PasswordHasher.generateSalt();
        String salt2 = PasswordHasher.generateSalt();
        assertNotEquals(salt1, salt2);

        String hash = PasswordHasher.hash("MySecret99!", salt1);
        assertNotEquals("MySecret99!", hash);
        assertTrue(PasswordHasher.verify("MySecret99!", salt1, hash));
        assertFalse(PasswordHasher.verify("WrongPass99!", salt1, hash));
        assertFalse(PasswordHasher.verify("MySecret99!", salt2, hash));
        assertFalse(PasswordHasher.verify(null, salt1, hash));
    }

    @Test
    public void sha256MatchesDeterministically() {
        String a = PasswordHasher.sha256("user@example.com:123456");
        String b = PasswordHasher.sha256("user@example.com:123456");
        String c = PasswordHasher.sha256("user@example.com:654321");
        assertEquals(a, b);
        assertNotEquals(a, c);
    }
}
