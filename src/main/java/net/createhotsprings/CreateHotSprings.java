package net.createhotsprings;

import net.createhotsprings.bath.PaneSketch;
import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.Wetness;
import net.createhotsprings.client.SteamParticles;
import net.createhotsprings.compat.HSDisplaySources;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFeatures;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSCreativeTabs;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.registry.HSRecipes;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.network.PaneSketchPayload;
import net.createhotsprings.network.SteamPayload;
import net.createhotsprings.network.YuzuPickup;
import net.createhotsprings.spring.SpringSteam;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(CreateHotSprings.MOD_ID)
public class CreateHotSprings {
    public static final String MOD_ID = "japanese_hot_springs";

    public static boolean hasCreate() {
        return net.neoforged.fml.ModList.get().isLoaded("create");
    }

    public CreateHotSprings(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, HSConfig.SPEC);
        HSComponents.register(modEventBus);
        HSFluids.register(modEventBus);
        HSBlocks.register(modEventBus);
        net.createhotsprings.town.BantoTrades.register(modEventBus);
        net.createhotsprings.town.OnsenTown.TYPES.register(modEventBus);
        net.createhotsprings.town.TownLine.TYPES.register(modEventBus);
        net.createhotsprings.town.TownPieces.TYPES.register(modEventBus);
        net.createhotsprings.town.TownPlacement.TYPES.register(modEventBus);
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
            event.enqueueWork(net.createhotsprings.river.StreamSpill::registerInteractions));
        modEventBus.addListener(net.createhotsprings.flow.ChannelEntity::registerCapabilities);
        modEventBus.addListener(net.createhotsprings.flow.NozzleEntity::registerCapabilities);
        net.createhotsprings.flow.ChannelEffects.SOUNDS.register(modEventBus);
        net.createhotsprings.flow.ChannelEffects.PARTICLES.register(modEventBus);
        HSBlockEntities.register(modEventBus);
        HSFeatures.register(modEventBus);
        net.createhotsprings.item.ClothingItem.register(modEventBus);
        HSItems.register(modEventBus);
        HSCreativeTabs.register(modEventBus);
        HSRecipes.register(modEventBus);
        HSSounds.register(modEventBus);
        HSMobEffects.register(modEventBus);
        net.createhotsprings.registry.HSEntities.register(modEventBus);
        HSAttachments.register(modEventBus);
        if (hasCreate()) {
            net.createhotsprings.pipe.EmbeddedPipes.register(modEventBus);
            HSDisplaySources.register(modEventBus);
            net.createhotsprings.compat.CreateHeat.register();
            // The distributed JAR is built without the tests.
            if (!net.neoforged.fml.loading.FMLEnvironment.production) {
                modEventBus.addListener((net.neoforged.neoforge.event.RegisterGameTestsEvent event) -> {
                    event.register(net.createhotsprings.gametest.WellheadGameTests.class);
                    event.register(net.createhotsprings.gametest.CreatePumpGameTests.class);
                    event.register(net.createhotsprings.gametest.PipeGameTests.class);
                });
            }
        }
        if (net.createhotsprings.compat.ColdSweat.isLoaded() && !net.neoforged.fml.loading.FMLEnvironment.production) {
            modEventBus.addListener((net.neoforged.neoforge.event.RegisterGameTestsEvent event) ->
                event.register(net.createhotsprings.gametest.ColdSweatGameTests.class));
        }
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.sauna.Totonou::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.sauna.Sauna::onDrink);
        modEventBus.addListener(net.createhotsprings.sauna.SaunaStoveBlockEntity::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.spa.StoneBathEntity::onDrink);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.bath.SpringDrag::breathe);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.bath.Chill::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.bath.Chill::onExpired);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Wetness::onAdded);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Wetness::onRemoved);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Wetness::onExpired);
        NeoForge.EVENT_BUS.addListener(Wetness::onLogin);
        NeoForge.EVENT_BUS.addListener(Inspectable::inspect);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.town.OnsenTown::finishTerrain);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.town.TownResident::tick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.town.TownWatch::onSpawn);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.bath.FarVents::onLevelTick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.town.BathFurniture::seatTick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.item.SpringMeterItem::inspect);
        modEventBus.addListener(WellheadBlockEntity::registerCapabilities);
        modEventBus.addListener(BathSpoutBlockEntity::registerCapabilities);
        modEventBus.addListener(BathDrainBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createhotsprings.item.HotSpringBucketItem::registerCapabilities);
        modEventBus.addListener(net.createhotsprings.bath.BathFilterBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createhotsprings.food.FoodSteamerBlockEntity::registerCapabilities);
        modEventBus.addListener(CreateHotSprings::payloads);
        NeoForge.EVENT_BUS.addListener(SpringSteam::onChunkSent);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.effect.Hygiene::tick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.effect.SpaTrades::opened);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.createhotsprings.river.RiverDigging::onBreak);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.createhotsprings.river.RiverDigging::onPlace);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.river.RiverDigging::onLevelTick);
        NeoForge.EVENT_BUS.addListener(Bathing::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.river.HotStreams::onEntityTick);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.river.HotStreams::onUseItem);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.river.HotSpringGravelBlock::onUseItem);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.flow.ColdSpring::onUseItem);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.item.HotSpringBucketItem::onUseItem);
        NeoForge.EVENT_BUS.addListener(net.createhotsprings.effect.InvigoratedEffect::onApplicable);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, Bathing::onRegenerationApplicable);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        // The handlers to the client only run there, where SteamParticles exists.
        event.registrar("1").playToClient(SteamPayload.TYPE, SteamPayload.STREAM_CODEC, (payload, context) -> SteamParticles.receive(payload))
            .playToServer(YuzuPickup.TYPE, YuzuPickup.CODEC, (payload, context) -> payload.collect(context.player()))
            .playBidirectional(PaneSketchPayload.TYPE, PaneSketchPayload.STREAM_CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    PaneSketch.share(player, payload);
                } else {
                    SteamParticles.receive(payload);
                }
            });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
