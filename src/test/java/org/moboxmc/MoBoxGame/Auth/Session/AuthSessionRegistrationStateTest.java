package org.moboxmc.MoBoxGame.Auth.Session;

import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AuthSessionRegistrationStateTest {
    @Test
    public void registrationLookupRunsOncePerSession() {
        AuthSession session = new AuthSession(1000L);
        assertEquals(AuthSession.RegistrationState.UNKNOWN,session.getRegistrationState());
        assertTrue(session.beginRegistrationCheck());
        assertFalse(session.beginRegistrationCheck());
        assertEquals(AuthSession.RegistrationState.CHECKING,session.getRegistrationState());
        assertTrue(session.finishRegistrationCheck(AuthSession.RegistrationState.REGISTERED));
        assertFalse(session.finishRegistrationCheck(AuthSession.RegistrationState.UNREGISTERED));
        assertEquals(AuthSession.RegistrationState.REGISTERED,session.getRegistrationState());
    }

    @Test
    public void commandUpdateWinsOverInFlightLookupAndSurvivesRouteReset() {
        AuthSession session = new AuthSession(1000L);
        assertTrue(session.beginRegistrationCheck());
        session.setRegistrationState(AuthSession.RegistrationState.REGISTERED);
        assertFalse(session.finishRegistrationCheck(AuthSession.RegistrationState.UNREGISTERED));
        session.markAuthenticated(2000L);
        session.markLobbyRetry(2500L);
        assertEquals(2500L,session.getLastLobbyRetryAt());
        session.resetAuthentication(3000L);
        assertEquals(0L,session.getLastLobbyRetryAt());
        assertEquals(3000L,session.getJoinedAt());
        assertFalse(session.isAuthenticated());
        assertEquals(AuthSession.RegistrationState.REGISTERED,session.getRegistrationState());
    }

    @Test
    public void managerKeepsRegistrationCacheWhenAuthenticationIsReset() {
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        AuthSessionManager sessions = new AuthSessionManager();
        sessions.start(playerId,1000L);
        sessions.setRegistrationState(playerId,AuthSession.RegistrationState.UNREGISTERED);
        sessions.markAuthenticated(playerId,2000L);
        sessions.resetAuthentication(playerId,3000L);
        assertFalse(sessions.isAuthenticated(playerId));
        assertEquals(AuthSession.RegistrationState.UNREGISTERED,
                sessions.get(playerId).getRegistrationState());
    }
}