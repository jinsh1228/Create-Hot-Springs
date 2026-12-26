package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** The original model keeps all its ports. The frame or wall only occupies the space above its sides. */
final class FlumeFrameModel extends BakedModelWrapper<BakedModel> {
    private static final ModelResourceLocation FRAME = ModelResourceLocation.standalone(CreateHotSprings.id("block/flume_frame"));
    private static final ModelResourceLocation LINING = ModelResourceLocation.standalone(CreateHotSprings.id("block/flume_lining"));
    private static final ModelProperty<BlockState> MATERIAL = new ModelProperty<>();
    private static final Map<BlockState, List<BakedQuad>> WALLS = new ConcurrentHashMap<>();
    private static List<BakedQuad> frame = List.of();
    private static List<BakedQuad> lining = List.of();

    private FlumeFrameModel(BakedModel original) {
        super(original);
    }

    static void register(IEventBus bus) {
        bus.addListener((ModelEvent.RegisterAdditional event) -> {
            event.register(FRAME);
            event.register(LINING);
        });
        bus.addListener((ModelEvent.ModifyBakingResult event) -> HSBlocks.FLUMES.values().forEach(block -> {
            var wrappers = new java.util.IdentityHashMap<BakedModel, FlumeFrameModel>();
            for (var state : block.get().getStateDefinition().getPossibleStates()) {
                if (state.getValue(ChannelBlock.FRAMED)) {
                    event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                        (key, model) -> wrappers.computeIfAbsent(model, FlumeFrameModel::new));
                }
            }
        }));
        bus.addListener((ModelEvent.BakingCompleted event) -> {
            frame = event.getModels().get(FRAME).getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null);
            lining = event.getModels().get(LINING).getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null);
            WALLS.clear();
        });
        bus.addListener((RegisterColorHandlersEvent.Block event) -> HSBlocks.FLUMES.values().forEach(block ->
            event.register((state, level, pos, index) -> {
                if (level != null && pos != null && level.getBlockEntity(pos) instanceof ChannelEntity channel && channel.lining() != null) {
                    return event.getBlockColors().getColor(channel.lining(), level, pos, index);
                }
                return -1;
            }, block.get())));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        if (level.getBlockEntity(pos) instanceof ChannelEntity channel && channel.lining() != null) {
            return data.derive().with(MATERIAL, channel.lining()).build();
        }
        return data;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
        var original = super.getQuads(state, side, random, data, type);
        if (side != null || type != null && type != RenderType.solid()) {
            return original;
        }
        var material = data.get(MATERIAL);
        var added = material == null ? frame : WALLS.computeIfAbsent(material, FlumeFrameModel::wall);
        var quads = new ArrayList<>(original);
        quads.addAll(added);
        return quads;
    }

    private static List<BakedQuad> wall(BlockState material) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(material);
        var random = RandomSource.create(0);
        var result = new ArrayList<BakedQuad>();
        for (var quad : lining) {
            var faces = model.getQuads(material, quad.getDirection(), random, ModelData.EMPTY, null);
            var sprite = faces.isEmpty() ? model.getParticleIcon(ModelData.EMPTY) : faces.getFirst().getSprite();
            int tint = faces.isEmpty() ? -1 : faces.getFirst().getTintIndex();
            var source = quad.getSprite();
            var vertices = quad.getVertices().clone();
            for (int at = IQuadTransformer.UV0; at < vertices.length; at += IQuadTransformer.STRIDE) {
                float u = source.getUOffset(Float.intBitsToFloat(vertices[at]));
                float v = source.getVOffset(Float.intBitsToFloat(vertices[at + 1]));
                vertices[at] = Float.floatToRawIntBits(sprite.getU(u));
                vertices[at + 1] = Float.floatToRawIntBits(sprite.getV(v));
            }
            result.add(new BakedQuad(vertices, tint, quad.getDirection(), sprite, quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return result;
    }
}
