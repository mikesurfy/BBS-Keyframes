package com.bbsae.export;

import com.bbsae.data.AnchorNull;
import com.bbsae.data.CameraFrameSample;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class AfterEffectsJsxExporter {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private AfterEffectsJsxExporter() {}

    public static Path export(
            String prefix,
            List<CameraFrameSample> samples,
            List<AnchorNull> anchors,
            double fps,
            int width,
            int height,
            double scale,
            Vec3 customOrigin,
            boolean useRealtimeTimestamps
    ) throws IOException {
        Path exportDir = FMLPaths.GAMEDIR.get().resolve("bbs_ae_exports");
        Files.createDirectories(exportDir);

        String stamp = LocalDateTime.now().format(FILE_TIME);
        String safePrefix = prefix.replaceAll("[^a-zA-Z0-9_-]", "_");
        Path outFile = exportDir.resolve(safePrefix + "_" + stamp + "_camera.jsx");

        CameraFrameSample first = samples.get(0);
        double ox = (customOrigin != null) ? customOrigin.x : first.x();
        double oy = (customOrigin != null) ? customOrigin.y : first.y();
        double oz = (customOrigin != null) ? customOrigin.z : first.z();

        double duration = useRealtimeTimestamps
                ? Math.max(samples.get(samples.size() - 1).timeSeconds() + (1.0 / fps), 1.0 / fps)
                : (samples.size() / fps);

        try (BufferedWriter w = Files.newBufferedWriter(outFile, StandardCharsets.UTF_8)) {
            w.write("// ============================================================\n");
            w.write("// BBS Mod -> Adobe After Effects 3D Camera Script (.jsx)\n");
            w.write("// Execute no AE: Arquivo > Scripts > Executar Arquivo de Script\n");
            w.write(String.format(Locale.ROOT, "// Frames: %d | FPS: %.3f | Res: %dx%d | Escala: %.1f px/bloco\n",
                    samples.size(), fps, width, height, scale));
            w.write(String.format(Locale.ROOT, "// Origem MC: (%.4f, %.4f, %.4f)\n", ox, oy, oz));
            w.write("// ============================================================\n\n");

            w.write("(function () {\n");
            w.write("    app.beginUndoGroup(\"Importar Camera BBS\");\n");
            w.write("    try {\n");
            w.write("        var comp = app.project.activeItem;\n");
            w.write("        if (!(comp && comp instanceof CompItem)) {\n");
            w.write(String.format(Locale.ROOT,
                    "            comp = app.project.items.addComp(\"BBS_%s\", %d, %d, 1.0, %.6f, %.6f);\n",
                    safePrefix, Math.max(width, 16), Math.max(height, 16), duration, fps));
            w.write("            comp.openInViewer();\n");
            w.write("        }\n\n");

            w.write("        var times = [");
            for (int i = 0; i < samples.size(); i++) {
                double t = useRealtimeTimestamps ? samples.get(i).timeSeconds() : (i / fps);
                if (i > 0) w.write(",");
                w.write(fmt(t));
            }
            w.write("];\n");

            w.write("        var positions = [");
            for (int i = 0; i < samples.size(); i++) {
                CameraFrameSample s = samples.get(i);
                double ax = (s.x() - ox) * scale;
                double ay = -(s.y() - oy) * scale;
                double az = -(s.z() - oz) * scale;
                if (i > 0) w.write(",");
                w.write("[" + fmt(ax) + "," + fmt(ay) + "," + fmt(az) + "]");
            }
            w.write("];\n");

            w.write("        var orientations = [");
            for (int i = 0; i < samples.size(); i++) {
                double yawAe = wrap360(samples.get(i).yaw() + 180.0);
                if (i > 0) w.write(",");
                w.write("[0," + fmt(yawAe) + ",0]");
            }
            w.write("];\n");

            w.write("        var xRots = [");
            for (int i = 0; i < samples.size(); i++) {
                double pitchAe = -samples.get(i).pitch();
                if (i > 0) w.write(",");
                w.write(fmt(pitchAe));
            }
            w.write("];\n");

            w.write("        var zRots = [");
            for (int i = 0; i < samples.size(); i++) {
                double rollAe = samples.get(i).roll();
                if (i > 0) w.write(",");
                w.write(fmt(rollAe));
            }
            w.write("];\n");

            w.write("        var vFovs = [");
            for (int i = 0; i < samples.size(); i++) {
                double fov = clamp(samples.get(i).verticalFov(), 1.0, 175.0);
                if (i > 0) w.write(",");
                w.write(fmt(fov));
            }
            w.write("];\n\n");

            w.write("        var cx = comp.width * 0.5;\n");
            w.write("        var cy = comp.height * 0.5;\n");
            w.write("        for (var i = 0; i < positions.length; i++) {\n");
            w.write("            positions[i][0] += cx;\n");
            w.write("            positions[i][1] += cy;\n");
            w.write("        }\n\n");

            w.write("        var zooms = [];\n");
            w.write("        for (var j = 0; j < vFovs.length; j++) {\n");
            w.write("            var rad = (vFovs[j] * Math.PI) / 360.0;\n");
            w.write("            zooms.push(comp.height / (2.0 * Math.tan(rad)));\n");
            w.write("        }\n\n");

            w.write("        var worldRoot = comp.layers.addNull();\n");
            w.write("        worldRoot.name = \"BBS_World_Origin\";\n");
            w.write("        worldRoot.threeDLayer = true;\n");
            w.write("        worldRoot.property(\"ADBE Transform Group\").property(\"ADBE Position\").setValue([cx, cy, 0]);\n\n");

            w.write("        var cam = comp.layers.addCamera(\"BBS_Camera\", [cx, cy]);\n");
            w.write("        cam.autoOrient = AutoOrientType.NO_AUTO_ORIENT;\n");
            w.write("        var tr = cam.property(\"ADBE Transform Group\");\n");
            w.write("        tr.property(\"ADBE Position\").setValuesAtTimes(times, positions);\n");
            w.write("        tr.property(\"ADBE Orientation\").setValuesAtTimes(times, orientations);\n");
            w.write("        tr.property(\"ADBE Rotate X\").setValuesAtTimes(times, xRots);\n");
            w.write("        tr.property(\"ADBE Rotate Y\").setValue(0);\n");
            w.write("        tr.property(\"ADBE Rotate Z\").setValuesAtTimes(times, zRots);\n\n");

            w.write("        var camOpts = cam.property(\"ADBE Camera Options Group\");\n");
            w.write("        camOpts.property(\"ADBE Camera Zoom\").setValuesAtTimes(times, zooms);\n");
            w.write("        cam.parent = worldRoot;\n\n");

            if (!anchors.isEmpty()) {
                w.write("        // Nulls 3D de referencia (/bbsae null <nome>)\n");
                for (AnchorNull a : anchors) {
                    double ax = (a.x() - ox) * scale;
                    double ay = -(a.y() - oy) * scale;
                    double az = -(a.z() - oz) * scale;
                    String safeName = a.name().replace("\\", "\\\\").replace("\"", "\\\"");
                    w.write("        (function () {\n");
                    w.write("            var n = comp.layers.addNull();\n");
                    w.write("            n.name = \"MC_" + safeName + "\";\n");
                    w.write("            n.threeDLayer = true;\n");
                    w.write(String.format(Locale.ROOT,
                            "            n.property(\"ADBE Transform Group\").property(\"ADBE Position\").setValue([cx + %s, cy + %s, %s]);\n",
                            fmt(ax), fmt(ay), fmt(az)));
                    w.write("            n.parent = worldRoot;\n");
                    w.write("        })();\n");
                }
                w.write("\n");
            }

            w.write("        alert(\"BBS Camera importada!\\nFrames: \" + times.length + \"\\nComp: \" + comp.name);\n");
            w.write("    } catch (err) {\n");
            w.write("        alert(\"Erro ao importar BBS Camera: \" + err.toString());\n");
            w.write("    } finally {\n");
            w.write("        app.endUndoGroup();\n");
            w.write("    }\n");
            w.write("})();\n");
        }

        return outFile;
    }

    private static double wrap360(double deg) {
        double m = deg % 360.0;
        return (m < 0.0) ? (m + 360.0) : m;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.5f", v);
    }
}
