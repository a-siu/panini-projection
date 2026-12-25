package dev.panini.fabric;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.panini.math.PaniniMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Renders the Panini world warp as a fullscreen post chain immediately after
 * {@code LevelRenderer.renderLevel} returns and before the hand/GUI projection
 * is set up.
 *
 * The chain samples {@code minecraft:main} into a temporary target and copies
 * the result back to {@code minecraft:main}. All GL work is performed on the
 * render thread; resource reloads are deferred to the next frame.
 */
public final class PaniniWarpRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger("panini");
    private static final ResourceLocation POST_CHAIN = ResourceLocation.fromNamespaceAndPath("panini", "shaders/post/panini.json");

    private static PostChain warpChain;
    private static int chainWidth = -1;
    private static int chainHeight = -1;
    private static boolean chainFailed;
    private static volatile boolean reloadPending;
    private static volatile double worldFovDegrees = 70.0;

    private PaniniWarpRuntime() {}

    /** Called from the {@code GameRenderer.getFov} tail mixin for the world pass. */
    public static void setWorldFov(double fovDegrees) {
        if (Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    /** Called from the GameRenderer shader reload hook. Runs off the GL thread. */
    public static void onResourceReload() {
        reloadPending = true;
    }

    /** Called on client shutdown; closes GL resources only if on the render thread. */
    public static void close() {
        if (RenderSystem.isOnRenderThread()) {
            closeChain();
            reloadPending = false;
        } else {
            reloadPending = true;
        }
    }

    /** Called on the render thread immediately after the level renderer returns. */
    public static void applyWarp() {
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }

        if (reloadPending) {
            reloadPending = false;
            closeChain();
        }

        if (chainFailed) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        if (mainTarget == null || mainTarget.width <= 0 || mainTarget.height <= 0) {
            return;
        }

        PostChain chain = ensureChain(minecraft, mainTarget);
        if (chain == null) {
            return;
        }

        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width != chainWidth || height != chainHeight) {
            chain.resize(width, height);
            chainWidth = width;
            chainHeight = height;
        }

        double aspect = (double) width / (double) height;
        double fovRadians = Math.toRadians(worldFovDegrees);
        double d = PaniniMath.DEFAULT_D;
        double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);
        double srcTanHalfFovY = Math.tan(fovRadians * 0.5);

        chain.setUniform("PaniniD", (float) d);
        chain.setUniform("PaniniHx", (float) extents[0]);
        chain.setUniform("PaniniVy", (float) extents[1]);
        chain.setUniform("PaniniAspect", (float) aspect);
        chain.setUniform("PaniniSrcTanHalfFovY", (float) srcTanHalfFovY);

        // Match vanilla post-processing state; the final copy pass clears and
        // writes the main color target, so rebind it for the hand renderer.
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(minecraft.getTimer().getGameTimeDeltaTicks());
        mainTarget.bindWrite(true);
        RenderSystem.enableDepthTest();
    }

    private static PostChain ensureChain(Minecraft minecraft, RenderTarget mainTarget) {
        if (warpChain != null) {
            return warpChain;
        }
        try {
            warpChain = new PostChain(
                minecraft.getTextureManager(),
                minecraft.getResourceManager(),
                mainTarget,
                POST_CHAIN
            );
            chainWidth = mainTarget.width;
            chainHeight = mainTarget.height;
            warpChain.resize(chainWidth, chainHeight);
            return warpChain;
        } catch (Exception e) {
            chainFailed = true;
            warpChain = null;
            LOGGER.error("Failed to load Panini post chain {}", POST_CHAIN, e);
            return null;
        }
    }

    private static void closeChain() {
        chainFailed = false;
        chainWidth = -1;
        chainHeight = -1;
        if (warpChain != null) {
            try {
                warpChain.close();
            } catch (Exception e) {
                LOGGER.warn("Failed to close Panini post chain", e);
            }
            warpChain = null;
        }
    }
}
