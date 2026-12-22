package net.createhotsprings.bath;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.spring.SpringRegion;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * A natural pool's spring vent (湧出口): where a hot spring wells up at the surface, one block of the pool's rim facing into it. It is a bath
 * spout that pours its own chunk's spring and keeps the pool at that spring's source temperature. Only the world generator places one; broken, it gives nothing back. Pipes still pour into it, and drains under the
 * pool still take the water, as at any bath.
 */
public class SpringVentBlock extends BathSpoutBlock {
    public static final MapCodec<SpringVentBlock> CODEC = simpleCodec(SpringVentBlock::new);

    /** Where the vent opens, which decides the spring it draws. Vents of worlds made before caves had springs read as surface ones. */
    public static final EnumProperty<Origin> ORIGIN = EnumProperty.create("origin", Origin.class);

    public enum Origin implements StringRepresentable {
        SURFACE("surface", SpringRegion.NONE),
        CAVE("cave", SpringRegion.CAVE),
        SEA_CAVE("sea_cave", SpringRegion.SEA_CAVE);

        private final String id;
        private final SpringRegion region;

        Origin(String id, SpringRegion region) {
            this.id = id;
            this.region = region;
        }

        /** The region an underground vent's spring is made from. */
        public SpringRegion region() {
            return region;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public SpringVentBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(ORIGIN, Origin.SURFACE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ORIGIN);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
}
