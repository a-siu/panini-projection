package dev.panini.neoforge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * Fullscreen Panini warp for Minecraft 1.20.1 (NeoForge legacy Forge fork).
 *
 * <p>Runs after {@code LevelRenderer.renderLevel} returns and before hand/HUD:
 * {@code main -> swap} through the {@code panini:panini} effect, then
 * {@code swap -> main} through the vanilla {@code blit} effect. The source world
 * projection is left untouched (horizontal-preserving "fit" mode); the pass
 * resamples the already rendered perspective world color texture.
 *
 * <p>PostChain program assets live under {@code assets/panini/shaders/...};
 * the fragment shader implements the uniforms fixed in docs/contracts.md
 * ({@code PaniniD}, {@code PaniniHx}, {@code PaniniVy}, {@code PaniniAspect},
 * {@code PaniniSrcTanHalfFovY}, sampler {@code DiffuseSampler}).
 */
public final class PaniniWarpRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation POST_CHAIN_ID =
        new ResourceLocation("panini", "shaders/post/panini.json");
    private static final String PANINI_PASS = "panini:panini";
    private static final String BLIT_PASS = "minecraft:blit";
    private static final double DEFAULT_FOV_DEGREES = 70.0;

    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static double worldFovDegrees = DEFAULT_FOV_DEGREES;
    private static PostChain postChain;
    private static PostPass paniniPass;
    private static RenderTarget swapTarget;
    private static int chainWidth = -1;
    private static int chainHeight = -1;
    private static boolean failed;

    private PaniniWarpRuntime() {
    }

    /**
     * Capture the world FOV returned by {@code GameRenderer.getFov(..., true)}.
     * Called from the mixin every frame before the world render pass.
     */
    public static void captureWorldFov(double fovDegrees) {
        if (Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    public static double getWorldFovDegrees() {
        return worldFovDegrees;
    }

    /**
     * Warp the main world color buffer. Safe to call every world frame; on
     * failure the pass is disabled and the vanilla image is preserved.
     */
    public static void warp(Minecraft minecraft, double fovDegrees, float partialTick) {
        if (failed || minecraft == null || !SETTINGS.getEnabled()) {
            return;
        }
        RenderTarget main = minecraft.getMainRenderTarget();
        if (main == null) {
            return;
        }
        int width = main.width;
        int height = main.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        if (postChain == null) {
            if (!initialize(minecraft, main, width, height)) {
                return;
            }
        } else if (width != chainWidth || height != chainHeight) {
            try {
                swapTarget.resize(width, height, Minecraft.ON_OSX);
                postChain.resize(width, height);
                chainWidth = width;
                chainHeight = height;
            } catch (Exception ex) {
                failed = true;
                closeChain();
                LOGGER.error("Failed to resize Panini post chain", ex);
                return;
            }
        }

        double aspect = (double) width / (double) height;
        double fovDegreesSafe = Double.isFinite(fovDegrees) && fovDegrees > 0.0
            ? fovDegrees
            : DEFAULT_FOV_DEGREES;
        double fovRadians = Math.toRadians(fovDegreesSafe);
        double tanHalfFov = Math.tan(fovRadians / 2.0);
        double d = SETTINGS.getD();
        double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);

        EffectInstance effect = paniniPass.getEffect();
        effect.safeGetUniform("PaniniD").set((float) d);
        effect.safeGetUniform("PaniniHx").set((float) extents[0]);
        effect.safeGetUniform("PaniniVy").set((float) extents[1]);
        effect.safeGetUniform("PaniniAspect").set((float) aspect);
        effect.safeGetUniform("PaniniSrcTanHalfFovY").set((float) tanHalfFov);

        RenderSystem.backupProjectionMatrix();
        try {
            postChain.process(partialTick);
        } catch (Exception ex) {
            failed = true;
            closeChain();
            LOGGER.error("Panini fullscreen warp failed; disabling Panini pass", ex);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            main.bindWrite(true);
        }
    }

    private static boolean initialize(Minecraft minecraft, RenderTarget main, int width, int height) {
        try {
            postChain = new PostChain(
                minecraft.getTextureManager(),
                minecraft.getResourceManager(),
                main,
                POST_CHAIN_ID
            );
            swapTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            swapTarget.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            paniniPass = postChain.addPass(PANINI_PASS, main, swapTarget);
            postChain.addPass(BLIT_PASS, swapTarget, main);
            postChain.resize(width, height);
            chainWidth = width;
            chainHeight = height;
            return true;
        } catch (Exception ex) {
            failed = true;
            closeChain();
            LOGGER.error("Failed to initialize Panini post chain", ex);
            return false;
        }
    }

    private static void closeChain() {
        if (postChain != null) {
            try {
                postChain.close();
            } catch (Exception ignored) {
                // best-effort cleanup
            }
            postChain = null;
        }
        if (swapTarget != null) {
            try {
                swapTarget.destroyBuffers();
            } catch (Exception ignored) {
                // best-effort cleanup
            }
            swapTarget = null;
        }
        paniniPass = null;
        chainWidth = -1;
        chainHeight = -1;
    }
}
