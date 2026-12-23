package com.bbsae.command;

import com.bbsae.capture.CameraRecorder;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

public final class BbsAeCommands {
    private BbsAeCommands() {}

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("bbsae")
                .then(Commands.literal("start")
                    .executes(ctx -> {
                        if (CameraRecorder.INSTANCE.startManualCapture()) {
                            msg("§a[BBS->AE] Gravação manual iniciada. Use /bbsae stop para exportar o .jsx.");
                        } else {
                            msg("§e[BBS->AE] Já existe uma gravação em andamento.");
                        }
                        return 1;
                    }))
                .then(Commands.literal("stop")
                    .executes(ctx -> {
                        CameraRecorder.INSTANCE.stopAndExport("manual");
                        return 1;
                    })
                    .then(Commands.argument("nome", StringArgumentType.word())
                        .executes(ctx -> {
                            String name = StringArgumentType.getString(ctx, "nome");
                            CameraRecorder.INSTANCE.stopAndExport(name);
                            return 1;
                        })))
                .then(Commands.literal("auto")
                    .then(Commands.argument("ativado", BoolArgumentType.bool())
                        .executes(ctx -> {
                            boolean on = BoolArgumentType.getBool(ctx, "ativado");
                            CameraRecorder.INSTANCE.setAutoExportOnBbsRender(on);
                            msg("§b[BBS->AE] Auto-export no render do BBS: " + (on ? "§aATIVADO" : "§cDESATIVADO"));
                            return 1;
                        })))
                .then(Commands.literal("scale")
                    .then(Commands.argument("pxPorBloco", DoubleArgumentType.doubleArg(1.0, 10000.0))
                        .executes(ctx -> {
                            double scale = DoubleArgumentType.getDouble(ctx, "pxPorBloco");
                            CameraRecorder.INSTANCE.setPixelsPerBlock(scale);
                            msg("§b[BBS->AE] Escala definida para §f" + scale + " px/bloco");
                            return 1;
                        })))
                .then(Commands.literal("fps")
                    .then(Commands.argument("valor", DoubleArgumentType.doubleArg(1.0, 240.0))
                        .executes(ctx -> {
                            double fps = DoubleArgumentType.getDouble(ctx, "valor");
                            CameraRecorder.INSTANCE.setManualFps(fps);
                            msg("§b[BBS->AE] FPS padrão (modo manual): §f" + fps);
                            return 1;
                        })))
                .then(Commands.literal("invertroll")
                    .then(Commands.argument("ativado", BoolArgumentType.bool())
                        .executes(ctx -> {
                            boolean inv = BoolArgumentType.getBool(ctx, "ativado");
                            CameraRecorder.INSTANCE.setInvertRoll(inv);
                            msg("§b[BBS->AE] Inverter sinal do Roll: " + (inv ? "§aSIM" : "§cNÃO"));
                            return 1;
                        })))
                .then(Commands.literal("origin")
                    .executes(ctx -> {
                        Minecraft mc = Minecraft.getInstance();
                        if (mc.player != null) {
                            Vec3 p = mc.player.position();
                            CameraRecorder.INSTANCE.setCustomOrigin(p);
                            msg(String.format("§b[BBS->AE] Origem 3D fixada em (%.2f, %.2f, %.2f)", p.x, p.y, p.z));
                        }
                        return 1;
                    })
                    .then(Commands.literal("reset")
                        .executes(ctx -> {
                            CameraRecorder.INSTANCE.setCustomOrigin(null);
                            msg("§b[BBS->AE] Origem resetada para o frame 0 da câmera.");
                            return 1;
                        })))
                .then(Commands.literal("null")
                    .then(Commands.argument("nome", StringArgumentType.word())
                        .executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            if (mc.player != null) {
                                String name = StringArgumentType.getString(ctx, "nome");
                                Vec3 p = mc.player.position();
                                CameraRecorder.INSTANCE.addAnchorNull(name, p);
                                msg(String.format("§a[BBS->AE] Null 3D '%s' salvo em (%.2f, %.2f, %.2f)", name, p.x, p.y, p.z));
                            }
                            return 1;
                        })))
                .then(Commands.literal("clearnulls")
                    .executes(ctx -> {
                        CameraRecorder.INSTANCE.clearAnchorNulls();
                        msg("§b[BBS->AE] Lista de Nulls 3D limpa.");
                        return 1;
                    }))
        );
    }

    private static void msg(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(text), false);
        }
    }
}
