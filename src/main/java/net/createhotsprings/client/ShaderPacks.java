package net.createhotsprings.client;

import java.lang.reflect.Method;

/** Detects a shader pack (Iris) without depending on it. Vapour is drawn with textured particle quads when one is active. */
final class ShaderPacks {
    private static Object api;
    private static Method inUse;
    private static boolean probed;

    private ShaderPacks() { }

    static boolean active() {
        if (!probed) {
            probed = true;
            try {
                var type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = type.getMethod("getInstance").invoke(null);
                inUse = type.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException | LinkageError e) {
                api = null;
            }
        }
        if (api == null) {
            return false;
        }
        try {
            return (Boolean) inUse.invoke(api);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
