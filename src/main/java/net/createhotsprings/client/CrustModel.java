package net.createhotsprings.client;

import java.util.List;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * A yunohana block whose pattern runs on into its neighbours, over the edges too. The pattern fills space and each face is a cut through it;
 * {@code tools/yunohana_crust.py} draws the cuts, 64 tiles to a sheet for each axis, and numbers the blocks as this class does.
 */
final class CrustModel extends BakedModelWrapper<BakedModel> {
    private static final int BLOCKS = 64;
    private static final int UP = 19;
    private static final int SOUTH = 10;
    private static final int ROW = 8;
    private static final ModelProperty<Integer> NUMBER = new ModelProperty<>();
    private static final ModelData[] DATA = new ModelData[BLOCKS];

    static {
        for (int i = 0; i < BLOCKS; i++) {
            DATA[i] = ModelData.builder().with(NUMBER, i).build();
        }
    }

    /** The one quad of each face, by the number of the block and the face. */
    private final List<BakedQuad>[] faces;

    @SuppressWarnings("unchecked")
    private CrustModel(BakedModel original, BlockState state) {
        super(original);
        faces = new List[BLOCKS * 6];
        for (var side : Direction.values()) {
            var quads = original.getQuads(state, side, RandomSource.create(0), ModelData.EMPTY, null);
            // The model itself is block 0; a far face is cut where the next block begins.
            int own = far(side);
            for (int i = 0; i < BLOCKS; i++) {
                int tile = i + own & BLOCKS - 1;
                int across = tile % ROW - own % ROW;
                int down = tile / ROW - own / ROW;
                faces[i * 6 + side.ordinal()] = quads.stream().map(quad -> moved(quad, across, down)).toList();
            }
        }
    }

    static int number(BlockPos pos) {
        return pos.getX() + UP * pos.getY() + SOUTH * pos.getZ() & BLOCKS - 1;
    }

    private static int far(Direction side) {
        return switch (side) {
            case EAST -> 1;
            case UP -> UP;
            case SOUTH -> SOUTH;
            default -> 0;
        };
    }

    private static BakedQuad moved(BakedQuad quad, int across, int down) {
        var sprite = quad.getSprite();
        float u = (sprite.getU1() - sprite.getU0()) / ROW * across;
        float v = (sprite.getV1() - sprite.getV0()) / ROW * down;
        var vertices = quad.getVertices().clone();
        for (int at = IQuadTransformer.UV0; at < vertices.length; at += IQuadTransformer.STRIDE) {
            vertices[at] = Float.floatToRawIntBits(Float.intBitsToFloat(vertices[at]) + u);
            vertices[at + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(vertices[at + 1]) + v);
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), sprite, quad.isShade(), quad.hasAmbientOcclusion());
    }

    static void register(IEventBus bus) {
        bus.addListener((ModelEvent.ModifyBakingResult event) -> HSBlocks.YUNOHANA_BLOCKS.values().forEach(block -> {
            for (var state : block.get().getStateDefinition().getPossibleStates()) {
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (key, model) -> new CrustModel(model, state));
            }
        }));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return DATA[number(pos)];
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
        var number = data.get(NUMBER);
        if (number == null || side == null || type != null && type != RenderType.solid()) {
            return originalModel.getQuads(state, side, random, data, type);
        }
        return faces[number * 6 + side.ordinal()];
    }
}
