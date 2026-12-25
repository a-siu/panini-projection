package dev.panini.fabric;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Matrix4f;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fullscreen post-process Panini warps for Minecraft 1.18.2 (Mojang mappings).
 *
 * <p>Rendering uses two {@link PostPass} passes: the first samples the main
 * framebuffer and writes the Panini-warped image into an offscreen
 * {@link TextureTarget}; the second uses the vanilla {@code blit} program to copy
 * the offscreen target back into the main framebuffer. This avoids any
 * read/write feedback on the same texture.</p>
 *
 * <p>Required assets placed by this module under the {@code minecraft}
 * namespace because 1.18.2 {@code EffectInstance} program names are resolved as
 * {@code minecraft:shaders/program/<name>.json}:</p>
 * <ul>
 *   <li>{@code assets/minecraft/shaders/program/panini.json}</li>
 *   <li>{@code assets/minecraft/shaders/program/panini.vsh}</li>
 *   <li>{@code assets/minecraft/shaders/program/panini.fsh}</li>
 * </ul>
 * <p>The vanilla {@code blit} program ({@code assets/minecraft/shaders/program/blit.*})
 * is supplied by Minecraft itself.</p>
 */
public final class PaniniWarpRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger("panini");
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static volatile double worldFovDegrees = Double.NaN;

    private static PostPass warpPass;
    private static PostPass blitPass;
    private static TextureTarget tempTarget;
    private static int targetWidth = -1;
    private static int targetHeight = -1;

    private PaniniWarpRuntime() {
    }

    /** Called from the Fabric client initializer. */
    public static void initialize() {
        worldFovDegrees = Double.NaN;
        LOGGER.info("Panini post-process warp initialized (1.19.1)");
    }

    /** Records the world FOV returned by {@code GameRenderer.getFov(..., true)}. */
    public static void recordWorldFov(double fovDegrees) {
        if (Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    /** Closes GL resources; called on resource reloads and before rebuilding targets. */
    public static void reset() {
        closePasses();
        LOGGER.debug("Panini post-process passes reset");
    }

    /**
     * Warps the main world framebuffer in place. Invoked from
     * {@code GameRenderer.renderLevel} after {@code LevelRenderer.renderLevel}
     * returns and before the hand/HUD are rendered.
     */
    public static void renderWorld(Minecraft minecraft, float partialTicks) {
        if (minecraft == null || !SETTINGS.getEnabled()) {
            return;
        }

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        ensurePasses(minecraft, mainTarget, width, height);
        if (warpPass == null || blitPass == null) {
            return;
        }

        double fovDegrees = worldFovDegrees;
        if (!Double.isFinite(fovDegrees) || fovDegrees <= 0.0) {
            // 1.19.1 Options.fov() exposes an OptionInstance<Integer> in degrees.
            Integer optionsFov = minecraft.options.fov().get();
            fovDegrees = optionsFov != null ? optionsFov.doubleValue() : Double.NaN;
        }
        if (!Double.isFinite(fovDegrees) || fovDegrees <= 0.0) {
            return;
        }
        fovDegrees = Math.max(1.0, Math.min(179.0, fovDegrees));

        double fovRadians = Math.toRadians(fovDegrees);
        double aspect = (double) width / (double) height;
        double d = SETTINGS.getD();
        double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);
        double tanHalfFovY = Math.tan(fovRadians * 0.5);

        EffectInstance effect = warpPass.getEffect();
        effect.safeGetUniform("PaniniD").set((float) d);
        effect.safeGetUniform("PaniniHx").set((float) extents[0]);
        effect.safeGetUniform("PaniniVy").set((float) extents[1]);
        effect.safeGetUniform("PaniniAspect").set((float) aspect);
        effect.safeGetUniform("PaniniSrcTanHalfFovY").set((float) tanHalfFovY);

        RenderSystem.backupProjectionMatrix();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            // Pass 1: main framebuffer -> Panini shader -> offscreen target.
            warpPass.process(partialTicks);
            // Pass 2: offscreen target -> vanilla blit -> main framebuffer.
            blitPass.process(partialTicks);
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.restoreProjectionMatrix();
            // PostPass.process unbinds its output target; restore the main FBO+viewport.
            mainTarget.bindWrite(true);
        }
    }

    private static void ensurePasses(Minecraft minecraft, RenderTarget mainTarget, int width, int height) {
        if (warpPass != null && blitPass != null && tempTarget != null
                && targetWidth == width && targetHeight == height) {
            return;
        }

        closePasses();

        ResourceManager resourceManager = minecraft.getResourceManager();
        try {
            tempTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            warpPass = new PostPass(resourceManager, "panini", mainTarget, tempTarget);
            blitPass = new PostPass(resourceManager, "blit", tempTarget, mainTarget);

            // Matches PostChain.updateOrthoMatrix: flipped X/Y fullscreen-pixel ortho.
            Matrix4f ortho = Matrix4f.orthographic(
                (float) width, 0.0F,
                (float) height, 0.0F,
                0.1F, 1000.0F
            );
            warpPass.setOrthoMatrix(ortho);
            blitPass.setOrthoMatrix(ortho);

            targetWidth = width;
            targetHeight = height;
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Failed to initialize Panini post-processing passes", e);
            closePasses();
        }
    }

    private static void closePasses() {
        if (warpPass != null) {
            try {
                warpPass.close();
            } catch (RuntimeException e) {
                LOGGER.warn("Failed to close Panini warp pass", e);
            }
            warpPass = null;
        }
        if (blitPass != null) {
            try {
                blitPass.close();
            } catch (RuntimeException e) {
                LOGGER.warn("Failed to close Panini blit pass", e);
            }
            blitPass = null;
        }
        if (tempTarget != null) {
            tempTarget.destroyBuffers();
            tempTarget = null;
        }
        targetWidth = -1;
        targetHeight = -1;
    }
}
