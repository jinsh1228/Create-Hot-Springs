package net.createhotsprings.client;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.ponder.HotSpringsPonderPlugin;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSFluids;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@Mod(value = CreateHotSprings.MOD_ID, dist = Dist.CLIENT)
public class HotSpringsClient {
    public HotSpringsClient(IEventBus modEventBus) {
        modEventBus.addListener(HotSpringsClient::fluids);
        modEventBus.addListener(HotSpringsClient::setup);
        modEventBus.addListener(HotSpringsClient::renderers);
        DocShots.register();
        NeoForge.EVENT_BUS.addListener(SteamParticles::onTick);
        NeoForge.EVENT_BUS.addListener(SteamParticles::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(SteamParticles::onLoggingOut);
    }

    private static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PonderIndex.addPlugin(new HotSpringsPonderPlugin()));
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HSBlockEntities.BATH_SPOUT.get(), BathSpoutRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.NOTICE_BOARD.get(), NoticeBoardRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.YUBATAKE.get(), YubatakeRenderer::new);
    }

    /** Hot spring water is drawn with the tinted water textures, as Kombinat's process liquids are. */
    private static void fluids(RegisterClientExtensionsEvent event) {
        for (var fluid : HSFluids.all()) {
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override
                public ResourceLocation getStillTexture() {
                    return ResourceLocation.withDefaultNamespace("block/water_still");
                }

                @Override
                public ResourceLocation getFlowingTexture() {
                    return ResourceLocation.withDefaultNamespace("block/water_flow");
                }

                @Override
                public int getTintColor() {
                    return fluid.color();
                }
            }, fluid.type());
        }
    }
}
