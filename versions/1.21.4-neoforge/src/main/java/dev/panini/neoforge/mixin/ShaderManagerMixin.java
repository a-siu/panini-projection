package dev.panini.neoforge.mixin;

import dev.panini.neoforge.PaniniWarpRuntime;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
public abstract class ShaderManagerMixin {
    /**
     * Shader reload hook: the shader manager replaces its compilation cache
     * (including loaded post chains) on every resource reload, so drop our
     * reference and defer reloading to the next render-thread frame.
     */
    @Inject(
            method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("RETURN"),
            remap = false)
    private void panini$onShaderReload(
            ShaderManager.Configs configs,
            ResourceManager resourceManager,
            ProfilerFiller profiler,
            CallbackInfo callbackInfo) {
        PaniniWarpRuntime.onResourceReload();
    }
}
