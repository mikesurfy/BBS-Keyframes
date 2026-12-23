package com.bbsae.bbs;

import com.bbsae.BbsAeExportMod;
import org.joml.Vector3d;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Ponte via reflexão validada diretamente contra o bytecode de bbs-2.7-1.21.1.jar:
 * - BBSModClient.getVideoRecorder() -> VideoRecorder.isRecording() / getCounter()
 * - BBSModClient.getCameraController() -> getCurrent(), getPosition(), getYaw(), getPitch(), getRoll(), getFOV()
 * - BBSRendering.getVideoWidth(), getVideoHeight(), getMotionBlurFactor()
 * - BBSSettings.videoFrameRate.get()
 */
public final class BBSBridge {
    private static boolean initialized = false;
    private static boolean available = false;

    private static Method getVideoRecorderMethod;
    private static Method recorderIsRecordingMethod;
    private static Method recorderGetCounterMethod;

    private static Method getCameraControllerMethod;
    private static Method controllerGetCurrentMethod;
    private static Method controllerGetPositionMethod;
    private static Method controllerGetYawMethod;
    private static Method controllerGetPitchMethod;
    private static Method controllerGetRollMethod;
    private static Method controllerGetFovMethod;

    private static Method renderingGetVideoWidthMethod;
    private static Method renderingGetVideoHeightMethod;
    private static Method renderingGetMotionBlurFactorMethod;

    private static Field settingsVideoFrameRateField;
    private static Method valueGetMethod;

    public record BbsCameraSnapshot(double x, double y, double z, float yaw, float pitch, float roll, double fov) {}

    private BBSBridge() {}

    public static void init() {
        if (initialized) return;
        initialized = true;

        try {
            Class<?> clientClass = Class.forName("mchorse.bbs_mod.BBSModClient");
            getVideoRecorderMethod = findMethod(clientClass, "getVideoRecorder");
            getCameraControllerMethod = findMethod(clientClass, "getCameraController");

            Class<?> recorderClass = Class.forName("mchorse.bbs_mod.utils.VideoRecorder");
            recorderIsRecordingMethod = findMethod(recorderClass, "isRecording");
            recorderGetCounterMethod = findMethod(recorderClass, "getCounter");

            Class<?> controllerClass = Class.forName("mchorse.bbs_mod.camera.controller.CameraController");
            controllerGetCurrentMethod = findMethod(controllerClass, "getCurrent");
            controllerGetPositionMethod = findMethod(controllerClass, "getPosition");
            controllerGetYawMethod = findMethod(controllerClass, "getYaw");
            controllerGetPitchMethod = findMethod(controllerClass, "getPitch");
            controllerGetRollMethod = findMethod(controllerClass, "getRoll");
            controllerGetFovMethod = findMethod(controllerClass, "getFOV");

            Class<?> renderingClass = Class.forName("mchorse.bbs_mod.client.BBSRendering");
            renderingGetVideoWidthMethod = findMethod(renderingClass, "getVideoWidth");
            renderingGetVideoHeightMethod = findMethod(renderingClass, "getVideoHeight");
            renderingGetMotionBlurFactorMethod = findMethod(renderingClass, "getMotionBlurFactor");

            Class<?> settingsClass = Class.forName("mchorse.bbs_mod.BBSSettings");
            settingsVideoFrameRateField = findField(settingsClass, "videoFrameRate");

            available = (getVideoRecorderMethod != null && recorderIsRecordingMethod != null);
            BbsAeExportMod.LOGGER.info("[BBS->AE] BBSBridge conectado (videoRecorder={}, cameraController={})",
                    available, getCameraControllerMethod != null);
        } catch (Throwable t) {
            available = false;
            BbsAeExportMod.LOGGER.warn("[BBS->AE] BBS não encontrado no classpath ({}). Modo manual/vanilla ativo.", t.getMessage());
        }
    }

    public static boolean isAvailable() {
        return available;
    }

    public static boolean isBbsRecording() {
        if (!available) return false;
        try {
            Object recorder = getVideoRecorderMethod.invoke(null);
            if (recorder == null) return false;
            Object res = recorderIsRecordingMethod.invoke(recorder);
            return res instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int getRecordedFrameCounter() {
        if (!available || recorderGetCounterMethod == null) return -1;
        try {
            Object recorder = getVideoRecorderMethod.invoke(null);
            if (recorder == null) return -1;
            Object res = recorderGetCounterMethod.invoke(recorder);
            return (res instanceof Number n) ? n.intValue() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /**
     * Lê posição, yaw, pitch, roll (graus) e FOV vertical (graus) diretamente
     * do CameraController do BBS quando há um controlador ativo.
     */
    public static BbsCameraSnapshot readActiveCamera() {
        if (!available || getCameraControllerMethod == null || controllerGetCurrentMethod == null) {
            return null;
        }
        try {
            Object controller = getCameraControllerMethod.invoke(null);
            if (controller == null) return null;
            if (controllerGetCurrentMethod.invoke(controller) == null) return null;

            Object posObj = controllerGetPositionMethod.invoke(controller);
            if (!(posObj instanceof Vector3d pos)) return null;

            float yaw = ((Number) controllerGetYawMethod.invoke(controller)).floatValue();
            float pitch = ((Number) controllerGetPitchMethod.invoke(controller)).floatValue();
            float roll = ((Number) controllerGetRollMethod.invoke(controller)).floatValue();
            double fov = ((Number) controllerGetFovMethod.invoke(controller)).doubleValue();

            if (!Double.isFinite(pos.x) || !Float.isFinite(yaw) || !Double.isFinite(fov)) {
                return null;
            }
            return new BbsCameraSnapshot(pos.x, pos.y, pos.z, yaw, pitch, roll, fov);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Retorna o FPS final do vídeo configurado em BBSSettings.videoFrameRate
     * (sem multiplicação do fator de motion blur).
     */
    public static int getFinalVideoFps(int defaultFps) {
        if (settingsVideoFrameRateField == null) return defaultFps;
        try {
            Object valObj = settingsVideoFrameRateField.get(null);
            if (valObj == null) return defaultFps;
            if (valueGetMethod == null) {
                valueGetMethod = findMethod(valObj.getClass(), "get");
            }
            if (valueGetMethod != null) {
                Object inner = valueGetMethod.invoke(valObj);
                if (inner instanceof Number n && n.intValue() > 0) {
                    return n.intValue();
                }
            }
        } catch (Throwable ignored) {
        }
        return defaultFps;
    }

    public static int getMotionBlurFactor() {
        if (!available || renderingGetMotionBlurFactorMethod == null) return 1;
        try {
            Object res = renderingGetMotionBlurFactorMethod.invoke(null);
            if (res instanceof Number n && n.intValue() >= 1) {
                return n.intValue();
            }
        } catch (Throwable ignored) {
        }
        return 1;
    }

    public static int getVideoWidth(int defaultWidth) {
        return invokeStaticInt(renderingGetVideoWidthMethod, defaultWidth);
    }

    public static int getVideoHeight(int defaultHeight) {
        return invokeStaticInt(renderingGetVideoHeightMethod, defaultHeight);
    }

    private static int invokeStaticInt(Method m, int fallback) {
        if (!available || m == null) return fallback;
        try {
            Object res = m.invoke(null);
            if (res instanceof Number n && n.intValue() > 0) {
                return n.intValue();
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static Method findMethod(Class<?> clazz, String name) {
        try {
            Method m = clazz.getMethod(name);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Field findField(Class<?> clazz, String name) {
        try {
            Field f = clazz.getField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            try {
                Field f = clazz.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e2) {
                return null;
            }
        }
    }
}
