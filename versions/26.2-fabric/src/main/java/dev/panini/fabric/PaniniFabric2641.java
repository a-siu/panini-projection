package dev.panini.fabric;

import net.fabricmc.api.ClientModInitializer;

/**
 * Client entrypoint for the 26.4.1 Fabric target. The Panini world warp is
 * installed by {@link dev.panini.fabric.mixin.GameRendererMixin} and executed
 * lazily by {@link PaniniWarpRuntime} once the first level frame renders.
 */
public final class PaniniFabric2641 implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // PaniniWarpRuntime holds no per-load state; its renderer resources are
        // created on the render thread on first use.
    }
}
