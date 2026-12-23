package com.bbsae;

import com.bbsae.bbs.BBSBridge;
import com.bbsae.capture.CameraRecorder;
import com.bbsae.command.BbsAeCommands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = BbsAeExportMod.MOD_ID, dist = Dist.CLIENT)
public class BbsAeExportMod {
    public static final String MOD_ID = "bbs_ae_export";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public BbsAeExportMod() {
        BBSBridge.init();
        NeoForge.EVENT_BUS.register(CameraRecorder.INSTANCE);
        NeoForge.EVENT_BUS.register(BbsAeCommands.class);
        LOGGER.info("[BBS->AE] Inicializado. BBS detectado: {}", BBSBridge.isAvailable());
    }
}
