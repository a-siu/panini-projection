package dev.panini.neoforge;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * NeoForge 26.1.2 entrypoint.
 *
 * <p>Plain Java so Kotlin for Forge's {@code kotlinforforge} language loader can
 * construct it directly from {@code @Mod} class scanning.</p>
 */
@Mod(PaniniNeoForgeMod.MOD_ID)
public final class PaniniNeoForgeMod {
    public static final String MOD_ID = "panini";
    public static final Logger LOGGER = LogUtils.getLogger();

    public PaniniNeoForgeMod() {
        LOGGER.info("Panini Projection loaded for NeoForge 26.1.2");
    }
}
