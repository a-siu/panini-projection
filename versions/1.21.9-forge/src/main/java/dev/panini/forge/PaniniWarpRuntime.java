package dev.panini.forge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.io.IOException;

/**
 * Applies the Panini warp to the main world color buffer via a Forge post chain
 * (assets/panini/shaders/post/panini.json) and restores render state afterwards.
 */
public final class PaniniWarpRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation POST_CHAIN = ResourceLocation.fromNamespaceAndPath("panini", "shaders/post/panini.json");
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static PostChain postChain;
    private static RenderTarget chainTarget;
    private static int chainWidth = -1;
    private static int chainHeight = -1;
    private static boolean failed;
    private static double worldFovDegrees = 70.0;

    private PaniniWarpRuntime() {
    }

    public static void setWorldFov(double fovDegrees) {
        if (Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    public static void warpWorld() {
        if (!SETTINGS.getEnabled() || failed) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return;
        }

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        PostChain chain = ensureChain(minecraft, mainTarget, width, height);
        if (chain == null) {
            return;
        }

        double aspect = (double) width / (double) height;
        double fovRadians = Math.toRadians(worldFovDegrees);
        double d = SETTINGS.getD();
        double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);
        double srcTanHalfFovY = Math.tan(fovRadians * 0.5);

        chain.setUniform("PaniniD", (float) d);
        chain.setUniform("PaniniHx", (float) extents[0]);
        chain.setUniform("PaniniVy", (float) extents[1]);
        chain.setUniform("PaniniAspect", (float) aspect);
        chain.setUniform("PaniniSrcTanHalfFovY", (float) srcTanHalfFovY);

        RenderSystem.backupProjectionMatrix();
        try {
            chain.process(0.0F);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            mainTarget.bindWrite(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(515);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.colorMask(true, true, true, true);
        }
    }

    private static PostChain ensureChain(Minecraft minecraft, RenderTarget mainTarget, int width, int height) {
        if (postChain != null && chainTarget == mainTarget) {
            if (chainWidth != width || chainHeight != height) {
                postChain.resize(width, height);
                chainWidth = width;
                chainHeight = height;
            }
            return postChain;
        }

        closeChain();
        try {
            PostChain chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), mainTarget, POST_CHAIN);
            chain.resize(width, height);
            postChain = chain;
            chainTarget = mainTarget;
            chainWidth = width;
            chainHeight = height;
            return chain;
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("Failed to load Panini post chain {}", POST_CHAIN, ex);
            failed = true;
            return null;
        }
    }

    private static void closeChain() {
        if (postChain != null) {
            try {
                postChain.close();
            } catch (RuntimeException ex) {
                LOGGER.warn("Failed to close Panini post chain", ex);
            }
        }
        postChain = null;
        chainTarget = null;
        chainWidth = -1;
        chainHeight = -1;
    }
}
