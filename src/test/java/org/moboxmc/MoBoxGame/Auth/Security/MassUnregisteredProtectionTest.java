package org.moboxmc.MoBoxGame.Auth.Security;

import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MassUnregisteredProtectionTest {
    @Test
    public void uniqueUnregisteredPlayersTriggerProtection() {
        MassUnregisteredProtection protection = new MassUnregisteredProtection(true,3,10L,60L);
        assertFalse(protection.recordUnregistered(id(1),1000L));
        assertFalse(protection.recordUnregistered(id(2),1000L));
        assertFalse(protection.recordUnregistered(id(1),1000L));
        assertTrue(protection.recordUnregistered(id(3),1000L));
        assertTrue(protection.isActive(1000L));
        assertEquals(3,protection.status(1000L).getUnregisteredCount());
    }

    @Test
    public void windowExpiryPreventsFalsePositive() {
        MassUnregisteredProtection protection = new MassUnregisteredProtection(true,3,5L,30L);
        assertFalse(protection.recordUnregistered(id(1),0L));
        assertFalse(protection.recordUnregistered(id(2),4000L));
        assertFalse(protection.recordUnregistered(id(3),11000L));
        assertFalse(protection.isActive(11000L));
        assertEquals(1,protection.status(11000L).getUnregisteredCount());
    }

    @Test
    public void registrationSuccessClearsAndCooldownStillApplies() {
        MassUnregisteredProtection protection = new MassUnregisteredProtection(true,2,10L,60L);
        protection.recordUnregistered(id(1),1000L);
        assertTrue(protection.recordUnregistered(id(2),1000L));
        protection.clear(id(1));
        protection.clear(id(2));
        assertTrue(protection.isActive(2000L));
        assertFalse(protection.isActive(61000L));
        assertEquals(0,protection.status(61000L).getUnregisteredCount());
    }

    @Test
    public void manualSwitchOverridesAutomaticState() {
        MassUnregisteredProtection protection = new MassUnregisteredProtection(false,3,10L,30L);
        protection.manualOn(1000L);
        assertTrue(protection.isActive(2000L));
        assertTrue(protection.status(2000L).isManual());
        protection.manualOff();
        assertFalse(protection.isActive(2000L));
        assertFalse(protection.status(2000L).isManual());
    }

    private UUID id(int value) {
        return UUID.fromString(String.format("00000000-0000-0000-0000-%012d",value));
    }
}