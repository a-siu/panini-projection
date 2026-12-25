package dev.panini.neoforge;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.panini.PaniniSettings;
import dev.panini.PlaneData;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

/**
 * Applies the fullscreen Panini inverse warp to the main color target after
 * the world has rendered and before the hand/HUD are drawn on 26.4.1.
 *
 * <p>Uses 26.4.1's RenderPearl command encoder API: the main target is sampled
 * into a temporary color-only target with the Panini fragment shader, then
 * blitted back to main. Main depth is deliberately untouched; render3dHud
 * clears it before drawing the hand.
 */
public final class PaniniWarpRuntime {
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static final BindGroupLayout PANINI_LAYOUT = BindGroupLayout.builder()
        .withUniform("DiffuseSampler", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("PaniniConfig", UniformType.UNIFORM_BUFFER)
        .build();

    private static final RenderPipeline PANINI_PIPELINE = RenderPipeline.builder()
        .withLocation("panini:post/panini")
        .withVertexShader("minecraft:core/screentriangle")
        .withFragmentShader("panini:post/panini")
        .withBindGroupLayout(PANINI_LAYOUT)
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .build();

    private static final int UNIFORM_BUFFER_SIZE = 32;
    private static final int UNIFORM_FLAGS = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;

    private static TextureTarget warpTarget;
    private static GpuBuffer uniformBuffer;

    private PaniniWarpRuntime() {
    }

    public static void apply(RenderTarget mainTarget, GameRenderState gameRenderState, CameraRenderState cameraState) {
        if (!SETTINGS.getEnabled() || mainTarget == null || cameraState == null) {
            return;
        }
        if (cameraState.isPanoramicMode || cameraState.isFrustumCaptured) {
            return;
        }
        WindowRenderState window = gameRenderState.windowRenderState;
        if (window == null || window.width <= 0 || window.height <= 0 || window.isMinimized) {
            return;
        }
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        Matrix4f projection = cameraState.projectionMatrix;
        if (projection == null) {
            return;
        }
        float m00 = Math.abs(projection.m00());
        float m11 = Math.abs(projection.m11());
        if (!Float.isFinite(m00) || !Float.isFinite(m11) || m00 <= 1.0e-6f || m11 <= 1.0e-6f) {
            return;
        }
        float extentX = 1.0f / m00;
        float extentY = 1.0f / m11;
        float aspect = extentX / extentY;
        if (!Float.isFinite(aspect) || aspect <= 0.0f) {
            return;
        }
        float fovY = 2.0f * (float) Math.atan(extentY);
        if (!(fovY > 1.0e-4f) || fovY >= (float) Math.PI - 1.0e-4f) {
            return;
        }
        PlaneData plane = SETTINGS.planeData(aspect, fovY);

        TextureTarget target = ensureWarpTarget(width, height);
        GpuBuffer uniforms = ensureUniformBuffer();
        if (target == null || uniforms == null) {
            return;
        }

        CompiledRenderPipeline warpPipeline = RenderSystem.getCompiledPipelineNullable(
            PANINI_PIPELINE,
            RenderPassLayouts.COLOR_ONLY.subpass(0)
        );
        CompiledRenderPipeline blitPipeline = RenderSystem.getCompiledPipelineNullable(
            RenderPipelines.TRACY_BLIT,
            RenderPassLayouts.COLOR_ONLY.subpass(0)
        );
        if (warpPipeline == null || blitPipeline == null) {
            return;
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UNIFORM_BUFFER_SIZE)
                .putFloat((float) plane.getD())
                .putFloat((float) plane.getHx())
                .putFloat((float) plane.getVy())
                .putFloat((float) plane.getAspect())
                .putFloat((float) plane.getSrcTanHalfFovY())
                .putFloat(0.0f)
                .putFloat(0.0f)
                .putFloat(0.0f)
                .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), data);
        }

        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        GpuTextureView mainColor = mainTarget.getColorTextureView();
        GpuTextureView warpColor = target.getColorTextureView();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(
            () -> "Panini warp",
            RenderPassLayouts.COLOR_ONLY,
            warpColor
        )) {
            pass.setPipeline(warpPipeline);
            pass.setUniform("PaniniConfig", uniforms);
            pass.setUniform("DiffuseSampler", mainColor, sampler);
            pass.draw(3, 1, 0, 0);
        }

        encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(
            () -> "Panini blit",
            RenderPassLayouts.COLOR_ONLY,
            mainColor
        )) {
            pass.setPipeline(blitPipeline);
            pass.setUniform("InSampler", warpColor, sampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static TextureTarget ensureWarpTarget(int width, int height) {
        if (warpTarget != null && (warpTarget.width != width || warpTarget.height != height)) {
            warpTarget.destroyBuffers();
            warpTarget = null;
        }
        if (warpTarget == null) {
            warpTarget = new TextureTarget("Panini warp", width, height, GpuFormat.RGBA8_UNORM, null);
        }
        return warpTarget;
    }

    private static GpuBuffer ensureUniformBuffer() {
        if (uniformBuffer != null && uniformBuffer.isClosed()) {
            uniformBuffer = null;
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "Panini warp config",
                UNIFORM_FLAGS,
                (long) UNIFORM_BUFFER_SIZE
            );
        }
        return uniformBuffer;
    }
}
