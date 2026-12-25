package dev.panini.neoforge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;

/**
 * Fullscreen Panini post-process pass for the 1.20.4 NeoForge renderer.
 *
 * <p>Applied immediately after {@code LevelRenderer.renderLevel} and before the hand/HUD, so
 * the world is warped but the HUD and first-person hand stay rectilinear.</p>
 *
 * <p>1.20.2-1.20.4 {@link PostChain} has no public uniform setter, so the chain is built
 * manually from {@code panini:panini} and vanilla {@code blit}, and the Panini uniforms are
 * written through the pass effect instance (the same approach as the 1.20.1 module).</p>
 */
public final class PaniniWarpRuntime {
    private static final ResourceLocation POST_CHAIN_ID =
            new ResourceLocation(PaniniNeoForgeMod.MOD_ID, "shaders/post/panini.json");
    private static final String PANINI_PASS = "panini:panini";
    private static final String BLIT_PASS = "minecraft:blit";
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static PostChain postChain;
    private static PostPass paniniPass;
    private static RenderTarget swapTarget;
    private static int chainWidth = -1;
    private static int chainHeight = -1;
    private static boolean failed;
    private static volatile boolean reloadPending;

    private PaniniWarpRuntime() {
    }

    public static void warpAfterWorld(Minecraft minecraft, double worldFovDegrees) {
        if (minecraft == null) {
            return;
        }
        if (reloadPending) {
            reloadPending = false;
            failed = false;
            closeChain();
        }
        if (failed || !SETTINGS.getEnabled()) {
            return;
        }
        if (!(worldFovDegrees > 0.0) || worldFovDegrees >= 180.0) {
            return;
        }

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        if (mainTarget == null) {
            return;
        }
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        if (postChain == null) {
            if (!initialize(minecraft, mainTarget, width, height)) {
                return;
            }
        } else if (width != chainWidth || height != chainHeight) {
            try {
                swapTarget.resize(width, height, Minecraft.ON_OSX);
                postChain.resize(width, height);
                chainWidth = width;
                chainHeight = height;
            } catch (RuntimeException exception) {
                failed = true;
                closeChain();
                PaniniNeoForgeMod.LOGGER.warn(
                        "Failed to resize Panini post chain; world rendering continues without Panini projection",
                        exception);
                return;
            }
        }

        double aspect = (double) width / (double) height;
        double fovRadians = Math.toRadians(worldFovDegrees);
        double d = SETTINGS.getD();
        double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);
        float srcTanHalfFovY = (float) Math.tan(fovRadians * 0.5);

        EffectInstance effect = paniniPass.getEffect();
        effect.safeGetUniform("PaniniD").set((float) d);
        effect.safeGetUniform("PaniniHx").set((float) extents[0]);
        effect.safeGetUniform("PaniniVy").set((float) extents[1]);
        effect.safeGetUniform("PaniniAspect").set((float) aspect);
        effect.safeGetUniform("PaniniSrcTanHalfFovY").set(srcTanHalfFovY);

        RenderSystem.backupProjectionMatrix();
        try {
            postChain.process(1.0F);
        } catch (RuntimeException exception) {
            failed = true;
            closeChain();
            PaniniNeoForgeMod.LOGGER.warn(
                    "Panini warp pass failed; world rendering continues without Panini projection",
                    exception);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            mainTarget.bindWrite(true);
        }
    }

    public static void onResourcesReloaded() {
        reloadPending = true;
    }

    private static boolean initialize(Minecraft minecraft, RenderTarget mainTarget, int width, int height) {
        try {
            postChain = new PostChain(
                    minecraft.getTextureManager(),
                    minecraft.getResourceManager(),
                    mainTarget,
                    POST_CHAIN_ID);
            swapTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            swapTarget.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            paniniPass = postChain.addPass(PANINI_PASS, mainTarget, swapTarget);
            postChain.addPass(BLIT_PASS, swapTarget, mainTarget);
            postChain.resize(width, height);
            chainWidth = width;
            chainHeight = height;
            return true;
        } catch (Exception exception) {
            failed = true;
            closeChain();
            PaniniNeoForgeMod.LOGGER.error("Failed to initialize Panini post chain", exception);
            return false;
        }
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
        if (swapTarget != null) {
            try {
                swapTarget.destroyBuffers();
            } catch (RuntimeException exception) {
                PaniniNeoForgeMod.LOGGER.warn("Failed to destroy Panini swap target", exception);
            }
            swapTarget = null;
        }
        paniniPass = null;
        chainWidth = -1;
        chainHeight = -1;
    }
}
