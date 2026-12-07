package org.moboxmc.MoBoxGame.Auth.Integration;

import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;

public class AuthStateProtocolTest {
    @Test
    public void authSuccessPayloadIsStableUtf8Text() throws Exception {
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        String payload = "v1|AUTH_SUCCESS|00000000-0000-0000-0000-000000000001";
        assertEquals(payload,AuthStateProtocol.encodeAuthSuccess(playerId));
        assertEquals(payload,new String(AuthStateProtocol.encodeAuthSuccessBytes(playerId),"UTF-8"));
    }
}