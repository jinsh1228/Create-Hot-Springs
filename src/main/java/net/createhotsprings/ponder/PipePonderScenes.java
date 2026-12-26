package net.createhotsprings.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createhotsprings.client.PipeStreamElement;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.flow.PipeStream;
import net.createhotsprings.pipe.EmbeddedPipeBlock;
import net.createhotsprings.pipe.EmbeddedPipeBlockEntity;
import net.createhotsprings.pipe.EmbeddedPipes;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Create's pipes round a bath: the fall at an open end, the pipe hidden in a wall, and the rock outlet of an open-air bath. */
public final class PipePonderScenes {
    private static final float SURFACE = 2.78f;
    /** The pipe in the wall over the bath; its open end faces north, over the water. */
    private static final BlockPos IN_WALL = new BlockPos(3, 4, 5);

    private PipePonderScenes() { }

    /** A filled-in pipe that joins the sides given. */
    static BlockState embedded(EmbeddedPipeBlock.Fill fill, Direction... sides) {
        var state = EmbeddedPipes.BLOCK.get().defaultBlockState().setValue(EmbeddedPipeBlock.FILL, fill);
        for (var side : sides) {
            state = state.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), true);
        }
        return state;
    }

    /** A bare pipe that joins the sides given. */
    static BlockState pipe(Direction... sides) {
        var state = AllBlocks.FLUID_PIPE.getDefaultState();
        for (var side : Direction.values()) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), java.util.List.of(sides).contains(side));
        }
        return state;
    }

    static void fill(CreateSceneBuilder scene, BlockPos pos, Block block, Direction... sides) {
        var fill = block == Blocks.GLASS ? EmbeddedPipeBlock.Fill.CLEAR : EmbeddedPipeBlock.Fill.SOLID;
        scene.world().setBlock(pos, embedded(fill, sides), true);
        scene.world().modifyBlockEntity(pos, EmbeddedPipeBlockEntity.class, pipe -> pipe.fill(block.defaultBlockState(), new ItemStack(block)));
    }

    private static void fall(CreateSceneBuilder scene, BlockPos pipe, Direction side) {
        scene.addInstruction(ponder -> ponder.addElement(new PipeStreamElement(new PipeStream(pipe, side).preview(328, 120, SURFACE))));
    }

    private static void bath(CreateSceneBuilder scene, SceneBuildingUtil util) {
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.85f);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 2, 5), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, new BlockPos(1, 2, 3), 7000);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 3, 5, 5, 5, 6), Direction.DOWN);
        scene.idle(15);
    }

    public static void falls(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("pipe_falls", "Hot spring water from an open pipe");
        bath(scene, util);
        fall(scene, IN_WALL, Direction.NORTH);
        scene.overlay().showText(110)
            .text("Hot spring water that reaches the open end of a Create pipe falls out of it, as it does from the end of a flume.")
            .pointAt(util.vector().blockSurface(IN_WALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110)
            .text("In the pipe it stays exactly as hot as it went in, however long the way. Only the fall through the air cools it a little.")
            .pointAt(util.vector().centerOf(IN_WALL.south())).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(130)
            .text("It lands in the bath, flume or ground below. From an end that points down it drops straight, and from one that points up it wells over one side.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 4))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(110)
            .text("Only the hot spring water of this mod does so. Plain water, lava and other fluids leave a pipe as they always do in Create.")
            .independent(20).attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void embedding(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("embedded_pipe", "Hiding a pipe in a wall");
        bath(scene, util);
        fall(scene, IN_WALL, Direction.NORTH);
        scene.overlay().showText(90).text("A bare pipe leaves a gap in the wall around it.")
            .pointAt(util.vector().blockSurface(IN_WALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(IN_WALL.above()), Pointing.DOWN, 60).rightClick().withItem(new ItemStack(EmbeddedPipes.FRAME.get()));
        scene.idle(10);
        scene.world().setBlock(IN_WALL, embedded(EmbeddedPipeBlock.Fill.FRAME, Direction.NORTH, Direction.SOUTH), true);
        scene.overlay().showText(100).text("Use a Pipe Frame on one of Create's fluid pipes to put a frame over it. The pipe keeps the sides it is joined on.")
            .pointAt(util.vector().blockSurface(IN_WALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().topOf(IN_WALL.above()), Pointing.DOWN, 60).rightClick().withItem(new ItemStack(Blocks.STONE_BRICKS));
        scene.idle(10);
        fill(scene, IN_WALL, Blocks.STONE_BRICKS, Direction.NORTH, Direction.SOUTH);
        scene.overlay().showText(110).text("Then use a full block on the frame. It fills the space around the pipe and takes that block's look, and the water runs on through it.")
            .pointAt(util.vector().blockSurface(IN_WALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        fill(scene, IN_WALL, Blocks.GLASS, Direction.NORTH, Direction.SOUTH);
        scene.overlay().showText(90).text("Through glass the pipe can still be seen.")
            .pointAt(util.vector().blockSurface(IN_WALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(IN_WALL.above()), Pointing.DOWN, 60).rightClick().withItem(AllItems.WRENCH.asStack());
        scene.idle(10);
        scene.world().setBlock(IN_WALL, pipe(Direction.NORTH, Direction.SOUTH), true);
        scene.overlay().showText(100).text("A wrench takes the block out first and then the frame. Both come back, and the pipe stays.")
            .pointAt(util.vector().blockSurface(IN_WALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    public static void townOutlets(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var box = new BlockPos(2, 3, 5);
        var log = new BlockPos(6, 4, 5);
        scene.title("town_outlets", "Two baths from one spring");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.78f);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 7, 2, 5), Direction.DOWN);
        scene.idle(10);
        for (int x : new int[]{2, 6}) {
            BathPonderScenes.pour(scene, new BlockPos(x, 2, 1), 6000);
        }
        scene.world().showSection(util.select().fromTo(2, 1, 7, 6, 4, 8), Direction.NORTH);
        scene.idle(15);
        scene.overlay().showText(100).text("Split the flume at the back to supply both baths from one spring. Keep different springs on separate lines.")
            .pointAt(util.vector().topOf(4, 4, 7)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(2, 1, 6, 6, 4, 6), Direction.NORTH);
        scene.world().showSection(util.select().fromTo(1, 3, 5, 6, 4, 5), Direction.DOWN);
        scene.idle(15);
        scene.world().modifyBlockEntity(new BlockPos(4, 4, 8), ChannelEntity.class, part -> part.preview(318, 80, 0, -1, -1, 0));
        for (int x = 2; x <= 6; x++) {
            boolean split = x == 4;
            int grade = 1 + Math.abs(4 - x);
            scene.world().modifyBlockEntity(new BlockPos(x, 4, 7), ChannelEntity.class,
                part -> part.preview(318, split ? 80 : 40, split ? -1 : 0, split ? 0 : -1, split ? 0 : -1, grade));
        }
        for (var outlet : new BlockPos[]{box, log}) {
            scene.world().modifyBlockEntity(outlet.south(), ChannelEntity.class, part -> part.preview(317, 40, 0, -1, -1, 4));
            scene.world().modifyBlockEntity(outlet, NozzleEntity.class, part -> part.preview(316, 40, SURFACE));
        }
        scene.overlay().showText(110).text("Set a Hinoki Water Box on the rim, between two low ledges. Run a sloped flume into its back and leave the front notch clear.")
            .pointAt(util.vector().centerOf(box)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Rest the Hollow Log Spout on a post. Water flows over the end of the groove into the bath. Both outlets hold 500 mB and pour up to 16 mB per tick.")
            .pointAt(util.vector().of(log.getX() + .5, log.getY() + NozzleBlock.Kind.LOG.waterY(), log.getZ())).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void rock(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var rock = new BlockPos(3, 3, 5);
        scene.title("rock_outlet", "Hot water out of the rock");
        scene.configureBasePlate(0, 0, 8);
        scene.scaleSceneView(.85f);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 2, 5), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, new BlockPos(1, 2, 3), 7000);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 3, 5, 5, 3, 5), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(util.select().fromTo(3, 1, 6, 3, 3, 7), Direction.NORTH);
        scene.idle(15);
        for (int z = 6; z <= 7; z++) {
            int grade = 7 - z;
            scene.world().modifyBlockEntity(new BlockPos(3, 3, z), ChannelEntity.class, part -> part.preview(328, 60, 0, -1, -1, grade));
        }
        scene.world().modifyBlockEntity(rock, NozzleEntity.class, spout -> spout.preview(326, 80, SURFACE));
        scene.overlay().showText(100).text("Set the Rock Bath Outlet on the rim of an open-air bath. Water runs over the flat stone and falls in a stream as wide as the cleft.")
            .pointAt(util.vector().of(rock.getX() + .5, rock.getY() + NozzleBlock.Kind.ROCK.waterY(), rock.getZ())).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(120).text("A flume fits its back, so it needs no other mod. It pours up to 16 mB a tick, and holds 500 mB.")
            .pointAt(util.vector().topOf(rock.south())).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        var behind = rock.south();
        scene.world().showSection(util.select().fromTo(2, 1, 6, 2, 3, 6), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(4, 1, 6, 4, 3, 6), Direction.DOWN);
        scene.overlay().showControls(util.vector().topOf(behind), Pointing.DOWN, 35).rightClick().withItem(new ItemStack(EmbeddedPipes.FRAME.get()));
        scene.world().modifyBlock(behind, state -> state.setValue(ChannelBlock.FRAMED, true), false);
        scene.idle(45);
        scene.overlay().showControls(util.vector().topOf(behind), Pointing.DOWN, 35).rightClick().withItem(new ItemStack(Blocks.MOSSY_COBBLESTONE));
        scene.world().modifyBlockEntity(behind, ChannelEntity.class,
            part -> part.line(Blocks.MOSSY_COBBLESTONE.defaultBlockState(), new ItemStack(Blocks.MOSSY_COBBLESTONE)));
        scene.overlay().showText(110).text("Fit a Pipe Frame to a flat flume, then add a solid block. Only the gap above the channel closes. Sneak and use an empty hand to remove each part.")
            .pointAt(util.vector().topOf(behind)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().hideSection(util.select().fromTo(2, 1, 6, 4, 3, 7), Direction.SOUTH);
        scene.idle(20);
        scene.world().setBlock(rock.below(), embedded(EmbeddedPipeBlock.Fill.SOLID, Direction.UP, Direction.DOWN), false);
        fill(scene, rock.below(), Blocks.MOSSY_COBBLESTONE, Direction.UP, Direction.SOUTH);
        scene.overlay().showText(120).text("Where Create is installed, its pipes join it from behind or from below. A pipe hidden in the wall under it leaves only the rock in sight.")
            .pointAt(util.vector().centerOf(rock.below())).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }
}
