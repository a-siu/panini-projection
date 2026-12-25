package dev.panini.neoforge;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * Client-side entrypoint for the Minecraft 1.20.1 NeoForge (legacy Forge fork) target.
 *
 * <p>The mod is a pure client rendering feature: the mixin in
 * {@code dev.panini.neoforge.mixin.GameRendererMixin} wires
 * {@link PaniniWarpRuntime} after the world pass and before the hand/HUD pass.
 */
@Mod(PaniniNeoForgeMod.MOD_ID)
public final class PaniniNeoForgeMod {
    public static final String MOD_ID = "panini";
    private static final Logger LOGGER = LogUtils.getLogger();

    public PaniniNeoForgeMod() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            LOGGER.warn("Panini Projection is client-only and has no server behaviour");
            return;
        }
        LOGGER.info("Panini Projection loaded for Minecraft 1.20.1 (NeoForge legacy Forge)");
    }
}
