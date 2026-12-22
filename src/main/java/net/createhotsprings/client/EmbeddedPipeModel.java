package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.pipe.EmbeddedPipeBlock;
import net.createhotsprings.pipe.EmbeddedPipeBlockEntity;
import net.createhotsprings.pipe.EmbeddedPipes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Draws a filled-in pipe as the block in its frame. The model of the block state itself is the frame with the pipe in it, or only the pipe,
 * which shows through glass. An end that opens into the air gets a copper rim. Loaded only with Create.
 */
final class EmbeddedPipeModel extends BakedModelWrapper<BakedModel> {
    /** The sides that need a rim, one bit each by {@link Direction#ordinal()}. */
    private static final ModelProperty<Integer> RIMS = new ModelProperty<>();
    private static final ModelProperty<ModelData> WITHIN = new ModelProperty<>();
    private static final RenderType PIPE = RenderType.cutoutMipped();
    private static final Map<Direction, BakedModel> RIM = new EnumMap<>(Direction.class);

    private EmbeddedPipeModel(BakedModel original) {
        super(original);
    }

    static void register(IEventBus bus) {
        bus.addListener((ModelEvent.RegisterAdditional event) -> {
            for (var side : Direction.values()) {
                event.register(rim(side));
            }
        });
        bus.addListener((ModelEvent.ModifyBakingResult event) -> {
            for (var state : EmbeddedPipes.BLOCK.get().getStateDefinition().getPossibleStates()) {
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (key, model) -> new EmbeddedPipeModel(model));
            }
        });
        bus.addListener((ModelEvent.BakingCompleted event) -> {
            for (var side : Direction.values()) {
                RIM.put(side, event.getModels().get(rim(side)));
            }
        });
        bus.addListener((RegisterColorHandlersEvent.Block event) -> event.register((state, level, pos, index) -> {
            var material = level == null || pos == null ? null : EmbeddedPipeBlock.material(level, pos);
            return material == null ? -1 : event.getBlockColors().getColor(material, level, pos, index);
        }, EmbeddedPipes.BLOCK.get()));
    }

    private static ModelResourceLocation rim(Direction side) {
        return ModelResourceLocation.standalone(CreateHotSprings.id("block/pipe_rim_" + side.getName()));
    }

    private static BakedModel of(BlockState material) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(material);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        int rims = 0;
        for (var side : Direction.values()) {
            if (state.getValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side)) && level.getBlockState(pos.relative(side)).canBeReplaced()) {
                rims |= 1 << side.ordinal();
            }
        }
        var built = data.derive().with(RIMS, rims);
        var material = data.get(EmbeddedPipeBlockEntity.MATERIAL);
        if (material == null) {
            // Ponder and other worlds that are only drawn hand over no data of the block entity.
            material = EmbeddedPipeBlock.material(level, pos);
        }
        if (material != null) {
            built.with(EmbeddedPipeBlockEntity.MATERIAL, material);
            built.with(WITHIN, of(material).getModelData(level, pos, material, ModelData.EMPTY));
        }
        return built.build();
    }

    private static ModelData within(ModelData data) {
        var within = data.get(WITHIN);
        return within == null ? ModelData.EMPTY : within;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
        var quads = new ArrayList<BakedQuad>();
        var material = data.get(EmbeddedPipeBlockEntity.MATERIAL);
        if (material != null) {
            var model = of(material);
            var within = within(data);
            if (type == null || model.getRenderTypes(material, random, within).contains(type)) {
                quads.addAll(model.getQuads(material, side, random, within, type));
            }
        }
        if (type != null && type != PIPE) {
            return quads;
        }
        if (material == null || state != null && state.getValue(EmbeddedPipeBlock.FILL) != EmbeddedPipeBlock.Fill.SOLID) {
            quads.addAll(originalModel.getQuads(state, side, random, data, null));
        }
        var rims = data.get(RIMS);
        if (rims != null && side == null) {
            for (var open : Direction.values()) {
                if ((rims & 1 << open.ordinal()) != 0 && RIM.get(open) != null) {
                    quads.addAll(RIM.get(open).getQuads(state, null, random, ModelData.EMPTY, null));
                }
            }
        }
        return quads;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        var material = data.get(EmbeddedPipeBlockEntity.MATERIAL);
        var pipe = ChunkRenderTypeSet.of(PIPE);
        return material == null ? pipe : ChunkRenderTypeSet.union(pipe, of(material).getRenderTypes(material, random, within(data)));
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        var material = data.get(EmbeddedPipeBlockEntity.MATERIAL);
        return material == null ? super.getParticleIcon(data) : of(material).getParticleIcon(within(data));
    }
}
