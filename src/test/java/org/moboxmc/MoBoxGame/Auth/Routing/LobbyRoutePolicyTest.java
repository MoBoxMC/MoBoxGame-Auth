package org.moboxmc.MoBoxGame.Auth.Routing;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;

import static org.junit.Assert.assertEquals;

public class LobbyRoutePolicyTest {
    @Test
    public void autoPrefersProxyAndFallsBackWhenMissing() {
        assertEquals(LobbyRoutePolicy.Owner.PROXY,
                LobbyRoutePolicy.resolve(AuthSettings.LobbyRouteMode.AUTO,true));
        assertEquals(LobbyRoutePolicy.Owner.AUTH_FALLBACK,
                LobbyRoutePolicy.resolve(AuthSettings.LobbyRouteMode.AUTO,false));
    }

    @Test
    public void localFallbackNeverCompetesWithInstalledProxy() {
        assertEquals(LobbyRoutePolicy.Owner.PROXY,
                LobbyRoutePolicy.resolve(AuthSettings.LobbyRouteMode.LOCAL_FALLBACK,true));
        assertEquals(LobbyRoutePolicy.Owner.AUTH_FALLBACK,
                LobbyRoutePolicy.resolve(AuthSettings.LobbyRouteMode.LOCAL_FALLBACK,false));
    }

    @Test
    public void strictProxyModeReportsMissingProxy() {
        assertEquals(LobbyRoutePolicy.Owner.PROXY,
                LobbyRoutePolicy.resolve(AuthSettings.LobbyRouteMode.PROXY,true));
        assertEquals(LobbyRoutePolicy.Owner.PROXY_MISSING,
                LobbyRoutePolicy.resolve(AuthSettings.LobbyRouteMode.PROXY,false));
    }
}