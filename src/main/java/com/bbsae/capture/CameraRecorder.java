package com.bbsae.capture;

import com.bbsae.BbsAeExportMod;
import com.bbsae.bbs.BBSBridge;
import com.bbsae.data.AnchorNull;
import com.bbsae.data.CameraFrameSample;
import com.bbsae.export.AfterEffectsJsxExporter;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CameraRecorder {
    public static final CameraRecorder INSTANCE = new CameraRecorder();

    private boolean autoExportOnBbsRender = true;
    private double pixelsPerBlock = 100.0;
    private double manualFps = 60.0;
    private boolean invertRoll = false;
    private Vec3 customOrigin = null;

    private boolean recording = false;
    private boolean recordingFromBbs = false;
    private boolean wasBbsRecording = false;
    private double activeFps = 60.0;
    private int activeMotionBlurFactor = 1;
    private int activeSubframeCounter = 0;
    private int activeWidth = 1920;
    private int activeHeight = 1080;
    private long manualStartNanos = 0L;

    private double lastX, lastY, lastZ;
    private float lastYaw, lastPitch, lastRoll;
    private double lastVerticalFov = 70.0;
    private boolean frameCameraReady = false;

    private final List<CameraFrameSample> samples = new ArrayList<>();
    private final List<AnchorNull> anchorNulls = new ArrayList<>();

    private CameraRecorder() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        checkBbsRenderState();
        if (!recording) return;

        // Se o BBS CameraController estiver ativo, lê diretamente dele (inclui roll e FOV exatos)
        BBSBridge.BbsCameraSnapshot bbs = BBSBridge.readActiveCamera();
        if (bbs != null) {
            this.lastX = bbs.x();
            this.lastY = bbs.y();
            this.lastZ = bbs.z();
            this.lastYaw = bbs.yaw();
            this.lastPitch = bbs.pitch();
            this.lastRoll = bbs.roll();
            if (bbs.fov() > 0.5 && bbs.fov() < 179.0) {
                this.lastVerticalFov = bbs.fov();
            }
            this.frameCameraReady = true;
            return;
        }

        // Fallback para câmera vanilla / outros controladores
        Camera cam = event.getCamera();
        Vec3 pos = cam.getPosition();
        this.lastX = pos.x;
        this.lastY = pos.y;
        this.lastZ = pos.z;
        this.lastYaw = event.getYaw();
        this.lastPitch = event.getPitch();
        this.lastRoll = event.getRoll();
        this.frameCameraReady = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!recording) return;
        if (event.usedConfiguredFov()) {
            this.lastVerticalFov = event.getFOV();
        }
    }

    @SubscribeEvent
    public void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;

        if (recording && frameCameraReady) {
            // Se o BBS estiver usando Motion Blur (ex: 4x subframes por frame),
            // captura apenas 1 amostra por frame final de vídeo (no subframe central).
            boolean shouldStore = true;
            if (recordingFromBbs && activeMotionBlurFactor > 1) {
                int targetSubframe = activeMotionBlurFactor / 2;
                shouldStore = (activeSubframeCounter % activeMotionBlurFactor) == targetSubframe;
                activeSubframeCounter++;
            }

            if (shouldStore) {
                int idx = samples.size();
                double timeSec = recordingFromBbs
                        ? (idx / activeFps)
                        : ((System.nanoTime() - manualStartNanos) / 1_000_000_000.0);

                samples.add(new CameraFrameSample(
                        idx,
                        timeSec,
                        lastX, lastY, lastZ,
                        lastYaw, lastPitch,
                        invertRoll ? -lastRoll : lastRoll,
                        lastVerticalFov
                ));
            }
            frameCameraReady = false;
        }
    }

    private void checkBbsRenderState() {
        if (!autoExportOnBbsRender || !BBSBridge.isAvailable()) return;

        boolean bbsNow = BBSBridge.isBbsRecording();
        if (bbsNow && !wasBbsRecording) {
            startBbsSyncedCapture();
        } else if (!bbsNow && wasBbsRecording && recordingFromBbs) {
            stopAndExport("bbs_render");
        }
        wasBbsRecording = bbsNow;
    }

    private void startBbsSyncedCapture() {
        Minecraft mc = Minecraft.getInstance();
        this.samples.clear();
        this.recording = true;
        this.recordingFromBbs = true;
        this.frameCameraReady = false;
        this.activeSubframeCounter = 0;
        this.activeFps = BBSBridge.getFinalVideoFps((int) Math.round(manualFps));
        this.activeMotionBlurFactor = BBSBridge.getMotionBlurFactor();
        this.activeWidth = BBSBridge.getVideoWidth(mc.getWindow().getWidth());
        this.activeHeight = BBSBridge.getVideoHeight(mc.getWindow().getHeight());

        BbsAeExportMod.LOGGER.info("[BBS->AE] Render do BBS detectado! Gravando câmera ({}x{} @ {} fps, MB={}x)...",
                activeWidth, activeHeight, activeFps, activeMotionBlurFactor);
    }

    public boolean startManualCapture() {
        if (recording) return false;
        Minecraft mc = Minecraft.getInstance();
        this.samples.clear();
        this.recording = true;
        this.recordingFromBbs = false;
        this.frameCameraReady = false;
        this.activeSubframeCounter = 0;
        this.activeMotionBlurFactor = 1;
        this.activeFps = manualFps;
        this.activeWidth = mc.getWindow().getWidth();
        this.activeHeight = mc.getWindow().getHeight();
        this.manualStartNanos = System.nanoTime();
        return true;
    }

    public Path stopAndExport(String prefix) {
        if (!recording) return null;
        this.recording = false;
        boolean wasBbs = this.recordingFromBbs;
        this.recordingFromBbs = false;

        if (samples.isEmpty()) {
            sendChat("§e[BBS->AE] Nenhum frame foi capturado.");
            return null;
        }

        try {
            Path output = AfterEffectsJsxExporter.export(
                    prefix,
                    samples,
                    anchorNulls,
                    activeFps,
                    activeWidth,
                    activeHeight,
                    pixelsPerBlock,
                    customOrigin,
                    !wasBbs
            );
            sendChat("§a[BBS->AE] Exportado (" + samples.size() + " frames @ "
                    + activeFps + " fps): §f" + output.getFileName());
            BbsAeExportMod.LOGGER.info("[BBS->AE] Script .jsx salvo em: {}", output.toAbsolutePath());
            return output;
        } catch (Exception e) {
            sendChat("§c[BBS->AE] Erro ao exportar .jsx: " + e.getMessage());
            BbsAeExportMod.LOGGER.error("[BBS->AE] Falha ao exportar script AE", e);
            return null;
        }
    }

    public void addAnchorNull(String name, Vec3 pos) {
        anchorNulls.add(new AnchorNull(name, pos.x, pos.y, pos.z));
    }

    public void clearAnchorNulls() {
        anchorNulls.clear();
    }

    public List<AnchorNull> getAnchorNulls() {
        return Collections.unmodifiableList(anchorNulls);
    }

    public boolean isRecording() { return recording; }
    public boolean isAutoExportOnBbsRender() { return autoExportOnBbsRender; }
    public void setAutoExportOnBbsRender(boolean enabled) { this.autoExportOnBbsRender = enabled; }
    public double getPixelsPerBlock() { return pixelsPerBlock; }
    public void setPixelsPerBlock(double scale) { this.pixelsPerBlock = Math.max(1.0, scale); }
    public double getManualFps() { return manualFps; }
    public void setManualFps(double fps) { this.manualFps = Math.max(1.0, fps); }
    public boolean isInvertRoll() { return invertRoll; }
    public void setInvertRoll(boolean invertRoll) { this.invertRoll = invertRoll; }
    public void setCustomOrigin(Vec3 origin) { this.customOrigin = origin; }

    private void sendChat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(msg), false);
        }
    }
}
