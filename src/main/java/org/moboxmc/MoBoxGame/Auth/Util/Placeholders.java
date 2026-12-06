package org.moboxmc.MoBoxGame.Auth.Util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 命名占位符构造工具。
 */
public final class Placeholders {
    private Placeholders() {
    }

    public static Map<String,Object> of(Object... keyValues) {
        if (keyValues == null || keyValues.length == 0) {
            return Collections.emptyMap();
        }
        Map<String,Object> result = new LinkedHashMap<String,Object>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            if (keyValues[i] != null) {
                result.put(String.valueOf(keyValues[i]),keyValues[i + 1]);
            }
        }
        return result;
    }
}