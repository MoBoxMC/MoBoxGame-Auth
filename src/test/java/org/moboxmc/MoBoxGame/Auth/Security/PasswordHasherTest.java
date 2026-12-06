package org.moboxmc.MoBoxGame.Auth.Security;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class PasswordHasherTest {
    @Test
    public void hashAndVerify() {
        PasswordHasher hasher = new PasswordHasher(20000,16,256);
        String encoded = hasher.hash("Example123");
        assertTrue(encoded.startsWith("pbkdf2_sha256$1$20000$"));
        assertTrue(hasher.verify("Example123",encoded));
        assertFalse(hasher.verify("Example124",encoded));
    }

    @Test
    public void usesRandomSalt() {
        PasswordHasher hasher = new PasswordHasher(20000,16,256);
        String first = hasher.hash("Example123");
        String second = hasher.hash("Example123");
        assertNotEquals(first,second);
    }

    @Test
    public void malformedHashIsRejected() {
        PasswordHasher hasher = new PasswordHasher(20000,16,256);
        assertFalse(hasher.verify("Example123","not-a-hash"));
        assertFalse(hasher.verify("Example123","pbkdf2_sha256$1$bad$bad$bad"));
    }

    @Test
    public void detectsHashUpgrade() {
        PasswordHasher oldHasher = new PasswordHasher(10000,16,256);
        PasswordHasher newHasher = new PasswordHasher(20000,16,256);
        assertTrue(newHasher.needsUpgrade(oldHasher.hash("Example123")));
        assertFalse(newHasher.needsUpgrade(newHasher.hash("Example123")));
    }
}