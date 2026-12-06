package org.moboxmc.MoBoxGame.Auth.Security;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Auth.Config.UsernamePolicy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UsernamePolicyTest {
    private final UsernamePolicy policy = new UsernamePolicy(3,16);

    @Test
    public void acceptsMinecraftName() {
        assertTrue(policy.isValid("Player_01"));
        assertEquals("player_01",policy.normalize(" Player_01 "));
    }

    @Test
    public void rejectsInvalidNames() {
        assertFalse(policy.isValid("ab"));
        assertFalse(policy.isValid("玩家一号"));
        assertFalse(policy.isValid("bad-name"));
        assertFalse(policy.isValid(null));
    }
}