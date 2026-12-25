package dev.panini.neoforge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

/**
 * Fullscreen Panini post-process pass for the 1.21.1 NeoForge renderer.
 *
 * <p>Applied immediately after {@code LevelRenderer.renderLevel} and before the hand/HUD, so
 * the world is warped but the HUD and first-person hand stay rectilinear.</p>
 */
public final class PaniniWarpRuntime {
    private static final ResourceLocation POST_CHAIN_ID =
            ResourceLocation.fromNamespaceAndPath(PaniniNeoForgeMod.MOD_ID, "shaders/post/panini.json");
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static PostChain postChain;
    private static int lastWidth = -1;
    private static int lastHeight = -1;
    private static boolean failed;

    private PaniniWarpRuntime() {
    }

    public static void warpAfterWorld(Minecraft minecraft, double worldFovDegrees) {
        if (failed || !SETTINGS.getEnabled()) {
            return;
        }
        if (!(worldFovDegrees > 0.0) || worldFovDegrees >= 180.0) {
            return;
        }

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        try {
            if (postChain == null) {
                postChain = new PostChain(
                        minecraft.getTextureManager(),
                        minecraft.getResourceManager(),
                        mainTarget,
                        POST_CHAIN_ID);
                lastWidth = width;
                lastHeight = height;
            } else if (lastWidth != width || lastHeight != height) {
                postChain.resize(width, height);
                lastWidth = width;
                lastHeight = height;
            }

            double aspect = (double) width / (double) height;
            double fovRadians = Math.toRadians(worldFovDegrees);
            double d = SETTINGS.getD();
            double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);
            float srcTanHalfFovY = (float) Math.tan(fovRadians * 0.5);

            postChain.setUniform("PaniniD", (float) d);
            postChain.setUniform("PaniniHx", (float) extents[0]);
            postChain.setUniform("PaniniVy", (float) extents[1]);
            postChain.setUniform("PaniniAspect", (float) aspect);
            postChain.setUniform("PaniniSrcTanHalfFovY", srcTanHalfFovY);

            RenderSystem.backupProjectionMatrix();
            try {
                postChain.process(1.0F);
            } finally {
                RenderSystem.restoreProjectionMatrix();
                mainTarget.bindWrite(true);
            }
        } catch (IOException | RuntimeException exception) {
            failed = true;
            PaniniNeoForgeMod.LOGGER.warn(
                    "Panini warp pass failed; world rendering continues without Panini projection",
                    exception);
        }
    }

    public static void onResourcesReloaded() {
        closeChain();
        failed = false;
    }

    private static void closeChain() {
        if (postChain != null) {
            try {
                postChain.close();
            } catch (RuntimeException exception) {
                PaniniNeoForgeMod.LOGGER.warn("Failed to close Panini PostChain", exception);
            }
            postChain = null;
        }
        lastWidth = -1;
        lastHeight = -1;
    }
}
