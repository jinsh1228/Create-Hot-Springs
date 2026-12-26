package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.config.HSClientConfig;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@Mod(value = CreateHotSprings.MOD_ID, dist = Dist.CLIENT)
public class HotSpringsClient {
    public HotSpringsClient(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, HSClientConfig.SPEC);
        WaterLook.register(modEventBus);
        SteamLook.register(modEventBus);
        modEventBus.addListener(FaintSprites::onRegister);
        modEventBus.addListener(HotSpringsClient::fluids);
        modEventBus.addListener(SlopeDebris::register);
        modEventBus.addListener(HotSpringsClient::setup);
        modEventBus.addListener(HotSpringsClient::renderers);
        modEventBus.addListener(HotSpringsClient::particles);
        modEventBus.addListener(SlopeModel::wrap);
        VentModel.register(modEventBus);
        CrustModel.register(modEventBus);
        modEventBus.addListener(WellHandleRenderer::register);
        modEventBus.addListener(SaunaHud::register);
        modEventBus.addListener(SteamLayer::onReload);
        net.createhotsprings.flow.FallCatch.baths = JetFoot::surface;
        net.createhotsprings.flow.ChannelEffects.distanceSquared = pos -> {
            var eye = SpringAudio.ear();
            return eye.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        };
        net.createhotsprings.flow.ChannelEffects.boundsDistanceSquared = box -> box.distanceToSqr(SpringAudio.ear());
        net.createhotsprings.flow.ChannelEffects.steamShare = SteamLook::particleShare;
        net.createhotsprings.flow.ChannelEffects.steamRangeSquared = SteamLook::rangeSquared;
        net.createhotsprings.flow.ChannelEffects.sprayShare = SteamLook::sprayShare;
        FlumeFrameModel.register(modEventBus);
        if (CreateHotSprings.hasCreate()) {
            EmbeddedPipeModel.register(modEventBus);
        }
        net.createhotsprings.flow.PipeStream.viewer = PipeStreams::see;
        NeoForge.EVENT_BUS.addListener(PipeStreams::tick);
        NeoForge.EVENT_BUS.addListener(PipeStreams::render);
        // The distributed JAR is built without it.
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            DocShots.register();
        }
        LyingPose.register();
        FutonSleep.register();
        NeoForge.EVENT_BUS.addListener(SectionBanners::render);
        NeoForge.EVENT_BUS.addListener(SteamParticles::onTick);
        NeoForge.EVENT_BUS.addListener(IndoorSteam::tick);
        NeoForge.EVENT_BUS.addListener(IndoorSteam::render);
        NeoForge.EVENT_BUS.addListener(YuzuRenderer::pick);
        FogFinger.register(NeoForge.EVENT_BUS);
        WetBody.register(modEventBus);
        YukataModel.register(modEventBus);
        GetaModel.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(CavernSteam::tick);
        NeoForge.EVENT_BUS.addListener(CavernSteam::fog);
        NeoForge.EVENT_BUS.addListener(CavernSteam::colour);
        NeoForge.EVENT_BUS.addListener(PoolMist::tick);
        NeoForge.EVENT_BUS.addListener(RiverWaterRenderer::finish);
        NeoForge.EVENT_BUS.addListener(SteamLayer::tick);
        NeoForge.EVENT_BUS.addListener(SteamLayer::finish);
        NeoForge.EVENT_BUS.addListener(LateVapour::render);
        modEventBus.addListener(LakeSteam::register);
        modEventBus.addListener(LateVapour::register);
        modEventBus.addListener(BehindWater::register);
        NeoForge.EVENT_BUS.addListener(SteamLayer::onLoggingOut);
        net.createhotsprings.flow.ChannelEffects.localMist = PoolMist::sample;
        net.createhotsprings.flow.ChannelEffects.audio = WaterAudio::emit;
        net.createhotsprings.flow.ChannelEffects.fixtureAudio = FixtureSound::play;
        NeoForge.EVENT_BUS.addListener(HotStreamClient::tick);
        NeoForge.EVENT_BUS.addListener(HotStreamClient::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(HotStreamClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(HotStreamClient::onSectionGeometry);
        NeoForge.EVENT_BUS.addListener(HotStreamClient::onRender);
        NeoForge.EVENT_BUS.addListener(WorldWater::render);
        net.createhotsprings.river.StreamChunk.received = HotStreamClient::receive;
        net.createhotsprings.river.SpillChunk.received = HotStreamClient::spilled;
        NeoForge.EVENT_BUS.addListener(SpringAudio::begin);
        NeoForge.EVENT_BUS.addListener(SpringAudio::loaded);
        NeoForge.EVENT_BUS.addListener(SpringAudio::unloaded);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load event) -> ClientBlocks.chunk(event));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Unload event) -> ClientBlocks.chunk(event));
        NeoForge.EVENT_BUS.addListener(ClientBlocks::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(LoopSound::advance);
        NeoForge.EVENT_BUS.addListener(WaterLoopOffsets::start);
        NeoForge.EVENT_BUS.addListener(WaterAudio::tick);
        NeoForge.EVENT_BUS.addListener(WaterfallSounds::tick);
        NeoForge.EVENT_BUS.addListener(SpringAudio::finish);
        NeoForge.EVENT_BUS.addListener(WaterfallSounds::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(SteamParticles::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(SteamParticles::onLoggingOut);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) -> ShowerStream.clear());
    }

    private static void particles(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.VIBRA.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> new VibraBubble(level, x, y, z, dy, sprites));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.JET_BUBBLE.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> new JetBubble(level, x, y, z, dx, dy, dz, sprites));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.JET.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> new HydrothermalJet(level, x, y, z, dy, sprites));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.STEAM.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> new SteamParticle(level, x, y, z, dx, dy, dz, sprites, false));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.PLUME.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> new SteamParticle(level, x, y, z, dx, dy, dz, sprites, true));
        event.registerSpecial(net.createhotsprings.flow.ChannelEffects.LOYLY.get(),
            (type, level, x, y, z, dx, dy, dz) -> new LoylyBurst(level, x, y, z, (int) dx, (float) dy));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.SHOWER_STREAM.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> ShowerStream.of(level, x, y, z, (int) dx, (float) dy, dz > 0, sprites));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.SPRAY.get(), sprites ->
            (type, level, x, y, z, dx, dy, dz) -> new SprayParticle(level, x, y, z, dx, dy, dz, sprites));
        event.registerSpriteSet(net.createhotsprings.flow.ChannelEffects.DEW.get(), sprites -> (type, level, x, y, z, dx, dy, dz) ->
            dy == DewDrop.RING ? new DewDrop.Ring(level, x, y, z, sprites) : new DewDrop(level, x, y, z, dx, (int) dy, dz, sprites));
    }

    private static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(net.createhotsprings.registry.HSItems.SAUNA_LADLE.get(),
            CreateHotSprings.id("filled"), (stack, level, entity, seed) -> net.createhotsprings.sauna.SaunaLadleItem.ladles(stack) > 0 ? 1 : 0));
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(net.createhotsprings.registry.HSItems.YUOKE.get(),
            CreateHotSprings.id("filled"), (stack, level, entity, seed) -> stack.has(net.createhotsprings.registry.HSComponents.YUOKE_HOT.get()) ? 1 : 0));
        event.enqueueWork(() -> {
            for (var fluid : HSFluids.all()) {
                fluid.forms().forEach(form -> ItemBlockRenderTypes.setRenderLayer(form, RenderType.translucent()));
            }
        });
        if (CreateHotSprings.hasCreate()) {
            event.enqueueWork(CreatePonder::register);
        }
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HSBlockEntities.CHANNEL.get(), ChannelRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.NOZZLE.get(), NozzleRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.BATH_SPOUT.get(), BathSpoutRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.NOTICE_BOARD.get(), NoticeBoardRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.FOOD_STEAMER.get(), FoodSteamerRenderer::new);
        event.registerBlockEntityRenderer(HSBlockEntities.WELL_HANDLE.get(), WellHandleRenderer::new);
        event.registerEntityRenderer(net.createhotsprings.registry.HSEntities.SEAT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
    }

    /** Hot spring water is drawn with the tinted water textures. */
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

                @Override
                public int getTintColor(FluidState state, BlockAndTintGetter level, BlockPos pos) {
                    var block = level.getBlockState(pos);
                    return !block.is(HSBlocks.HOT_STREAM.get()) ? getTintColor() : level instanceof WaterMeeting.Joined ? -1 : HotStreamClient.color(level, pos);
                }

                /** The falls of a river are drawn as strands of water with the chunk, not as blocks of fluid. */
                @Override
                public boolean renderFluid(FluidState state, BlockAndTintGetter level, BlockPos pos, VertexConsumer out, BlockState block) {
                    if (!block.is(HSBlocks.HOT_STREAM.get())) {
                        return false;
                    }
                    if (block.getValue(HotStreamBlock.SPILLED)) {
                        // This water is found by its blocks, as ordinary water is. A scene has no other falls than those of its river.
                        return !(level instanceof Level) && OrdinaryFalls.replace(level, pos, block) || WaterMeeting.river(state, level, pos, out);
                    }
                    if (block.getValue(HotStreamBlock.FALLING)) {
                        return true;
                    }
                    return WaterMeeting.river(state, level, pos, out);
                }

                @Override
                public int getTintColor(FluidStack stack) {
                    if (stack.get(HSComponents.SPRING.get()) != null || stack.get(HSComponents.TREATMENT.get()) != null) {
                        return BathWaterColor.of(stack);
                    }
                    return getTintColor();
                }
            }, fluid.type());
        }
    }
}
