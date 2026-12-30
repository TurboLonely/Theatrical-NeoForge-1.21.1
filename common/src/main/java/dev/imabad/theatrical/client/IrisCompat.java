package dev.imabad.theatrical.client;

import java.lang.reflect.Method;

/**
 * Soft-dependency Iris / Oculus detector (cached reflection, zero overhead per frame).
 */
public final class IrisCompat {

    private static final long POLL_INTERVAL_NANOS = 250_000_000L;

    private static final Object IRIS_API_INSTANCE;
    private static final Method IS_SHADER_PACK_IN_USE;
    private static final Method IS_RENDERING_SHADOW_PASS;

    private static volatile boolean cachedShadersActive;
    private static volatile long lastPollNanos = Long.MIN_VALUE;

    static {
        Object instance = null;
        Method inUse = null;
        Method shadowPass = null;
        String[] apiClasses = {
                "net.irisshaders.iris.api.v0.IrisApi",
                "net.coderbot.iris.api.v0.IrisApi"
        };
        for (String cls : apiClasses) {
            try {
                Class<?> irisApi = Class.forName(cls);
                instance = irisApi.getMethod("getInstance").invoke(null);
                inUse = irisApi.getMethod("isShaderPackInUse");
                shadowPass = irisApi.getMethod("isRenderingShadowPass");
                break;
            } catch (Throwable ignored) {
            }
        }
        IRIS_API_INSTANCE = instance;
        IS_SHADER_PACK_IN_USE = inUse;
        IS_RENDERING_SHADOW_PASS = shadowPass;
    }

    private IrisCompat() {
    }

    public static boolean isShadersActive() {
        if (IS_SHADER_PACK_IN_USE == null) {
            return false;
        }
        long now = System.nanoTime();
        if (now - lastPollNanos >= POLL_INTERVAL_NANOS) {
            try {
                cachedShadersActive = (boolean) IS_SHADER_PACK_IN_USE.invoke(IRIS_API_INSTANCE);
            } catch (Throwable ignored) {
                cachedShadersActive = false;
            }
            lastPollNanos = now;
        }
        return cachedShadersActive;
    }

    public static boolean isRenderingShadowPass() {
        if (IS_RENDERING_SHADOW_PASS == null || !isShadersActive()) {
            return false;
        }
        try {
            return (boolean) IS_RENDERING_SHADOW_PASS.invoke(IRIS_API_INSTANCE);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
