package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Slopes are modelled as a flat flume that is then sheared: every vertex is lifted by the height of the incline at its place along the flow.
 * The ramp is exact and smooth, with the few elements of a flat flume instead of a stair of thin slices. The flat model sits at the low end;
 * the lift grows from nothing at the downstream edge to the rise (a block, or half a block) at the upstream edge.
 */
public final class SlopeModel extends BakedModelWrapper<BakedModel> {
    private final Direction facing;
    private final float rise;
    private final java.util.concurrent.ConcurrentMap<BakedQuad, BakedQuad> lifted =
        new java.util.concurrent.ConcurrentHashMap<>();

    private SlopeModel(BakedModel original, Direction facing, float rise) {
        super(original);
        this.facing = facing;
        this.rise = rise;
    }

    /** Wraps the baked model of every state of every slope block, and the inventory model of their items. */
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (var wood : net.createhotsprings.flow.FlumeWood.values()) {
            wrapBlock(models, HSBlocks.SLOPED_FLUMES.get(wood).get(), 1f);
            wrapBlock(models, HSBlocks.HALF_SLOPED_FLUMES.get(wood).get(), .5f);
        }
    }

    private static void wrapBlock(java.util.Map<ModelResourceLocation, BakedModel> models, ChannelBlock block, float rise) {
        for (var state : block.getStateDefinition().getPossibleStates()) {
            var key = BlockModelShaper.stateToModelLocation(state);
            var model = models.get(key);
            if (model != null) {
                models.put(key, new SlopeModel(model, state.getValue(ChannelBlock.FACING), rise));
            }
        }
        var key = ModelResourceLocation.inventory(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
        var model = models.get(key);
        if (model != null) {
            models.put(key, new SlopeModel(model, Direction.NORTH, rise));
        }
    }

    /** Items are drawn from the model these two hand back, so both must be this one and not the flat model inside it. */
    @Override
    public BakedModel applyTransform(net.minecraft.world.item.ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose, boolean leftHand) {
        originalModel.applyTransform(context, pose, leftHand);
        return this;
    }

    @Override
    public List<BakedModel> getRenderPasses(net.minecraft.world.item.ItemStack stack, boolean fabulous) {
        return List.of(this);
    }

    /** Items are drawn through this three-argument form, which the wrapper would otherwise hand straight to the flat model. */
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return getQuads(state, side, rand, ModelData.EMPTY, null);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        var quads = super.getQuads(state, side, rand, data, type);
        if (quads.isEmpty()) {
            return quads;
        }
        var sheared = new ArrayList<BakedQuad>(quads.size());
        for (var quad : quads) {
            sheared.add(lifted.computeIfAbsent(quad, this::lift));
        }
        return sheared;
    }

    private BakedQuad lift(BakedQuad quad) {
        int[] vertices = quad.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int at = i * 8;
            float x = Float.intBitsToFloat(vertices[at]);
            float y = Float.intBitsToFloat(vertices[at + 1]);
            float z = Float.intBitsToFloat(vertices[at + 2]);
            // How far along the flow the vertex is: 0 at the upstream edge, 1 at the downstream edge.
            float along = switch (facing) {
                case NORTH -> 1 - z;
                case SOUTH -> z;
                case EAST -> x;
                default -> 1 - x;
            };
            vertices[at + 1] = Float.floatToRawIntBits(y + rise * (1 - along));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
}
