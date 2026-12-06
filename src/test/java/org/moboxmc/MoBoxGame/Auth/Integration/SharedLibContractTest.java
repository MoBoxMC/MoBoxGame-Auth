package org.moboxmc.MoBoxGame.Auth.Integration;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Auth.MoBoxGameAuth;

import java.io.InputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SharedLibContractTest {
    @Test
    public void pluginDescriptorDependsOnSharedLib() throws Exception {
        String descriptor = read("plugin.yml");
        assertTrue(descriptor.contains("depends:"));
        assertTrue(descriptor.contains("MoBoxGame-Lib"));
    }

    @Test
    public void authUsesSharedLibApiAndPlatformAbstraction() throws Exception {
        assertEquals("org.moboxmc.MoBoxGame.Lib.API.LibApi",
                MoBoxGameAuth.class.getDeclaredField("lib").getType().getName());
        assertEquals("org.moboxmc.MoBoxGame.Lib.Platform.PlatformAdapter",
                MoBoxGameAuth.class.getDeclaredField("platform").getType().getName());
    }

    private String read(String resource) throws Exception {
        InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        if (input == null) {
            throw new IllegalStateException("缺少测试资源：" + resource);
        }
        try {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer,0,read);
            }
            return new String(output.toByteArray(),"UTF-8");
        } finally {
            input.close();
        }
    }
}