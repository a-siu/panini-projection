package dev.panini.forge;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(PaniniForgeMod.MOD_ID)
public final class PaniniForgeMod {
    public static final String MOD_ID = "panini";

    public PaniniForgeMod() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::clientSetup);
    }

    private void clientSetup(final FMLClientSetupEvent event) {
        event.enqueueWork(PaniniWarpRuntime::onClientSetup);
    }
}
