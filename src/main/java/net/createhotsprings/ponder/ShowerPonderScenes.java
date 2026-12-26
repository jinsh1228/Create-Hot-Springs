package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleEntity;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** A waterfall bath: a flume out of a wall, and a Create pipe, each ending in a shower spout over the bath. */
public final class ShowerPonderScenes {
    private static final BlockPos BATH_SPOUT = new BlockPos(1, 2, 4);
    private static final BlockPos FLUME_SPOUT = new BlockPos(3, 4, 5);
    private static final BlockPos PIPE_SPOUT = new BlockPos(3, 4, 2);
    /** Where the water of a bath poured full to a little under the rim stands. */
    private static final float SURFACE = 2.78f;

    private ShowerPonderScenes() {
    }

    /** The bath outlet: a Create pipe, an outlet on the rim and a broad sheet of water into the bath. */
    public static void outlet(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var outlet = new BlockPos(3, 3, 1);
        scene.title("bath_outlet", "Pouring water into a bath");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.9f);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 2, 5), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, new BlockPos(1, 2, 3), 7000);
        scene.idle(15);
        scene.world().showSection(util.select().position(outlet), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(100).text("A Bath Outlet is a stone spout for the rim of a bath. It works only where Create is installed.")
            .pointAt(util.vector().centerOf(outlet)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().position(3, 3, 0), Direction.SOUTH);
        scene.idle(10);
        scene.overlay().showText(100).text("A Create pipe fits its back. Face the front over the bath.")
            .pointAt(util.vector().centerOf(new BlockPos(3, 3, 0))).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().modifyBlockEntity(outlet, NozzleEntity.class, spout -> spout.preview(316, 80, SURFACE));
        scene.overlay().showText(110).text("It pours up to 16 mB a tick in a broad sheet that stops at the bath's surface. It holds 500 mB, and the water keeps its temperature and minerals.")
            .pointAt(util.vector().centerOf(outlet.below())).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().hideSection(util.select().position(3, 3, 0), Direction.NORTH);
        scene.idle(20);
        // The two pipes would join each other, so the upper one goes first.
        scene.world().setBlock(new BlockPos(3, 3, 0), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), false);
        scene.world().setBlock(new BlockPos(3, 2, 0), PipePonderScenes.pipe(Direction.NORTH, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(3, 2, 0), Direction.SOUTH);
        PipePonderScenes.fill(scene, outlet.below(), net.minecraft.world.level.block.Blocks.STONE_BRICKS, Direction.UP, Direction.NORTH);
        scene.overlay().showText(110).text("The pipe may come from below instead, here through the wall of the bath with a Pipe Frame and stone bricks around it.")
            .pointAt(util.vector().centerOf(outlet.below())).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().showSection(util.select().position(1, 3, 1), Direction.DOWN);
        scene.world().showSection(util.select().position(0, 3, 1), Direction.EAST);
        scene.idle(10);
        scene.world().modifyBlockEntity(new BlockPos(1, 3, 1), NozzleEntity.class, spout -> spout.preview(316, 80, SURFACE));
        scene.overlay().showText(120).text("The corner version sits in a corner of the bath and pours along the diagonal. It takes pipes on the two faces behind it and from below.")
            .pointAt(util.vector().centerOf(new BlockPos(1, 3, 1))).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void shower(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("shower_spout", "A waterfall bath");
        scene.configureBasePlate(0, 0, 8);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 5, 2, 6), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, BATH_SPOUT, 7000);
        scene.idle(15);

        scene.world().showSection(util.select().fromTo(1, 3, 6, 5, 5, 6), Direction.DOWN);
        scene.world().showSection(util.select().position(3, 4, 7), Direction.NORTH);
        scene.idle(10);
        scene.world().showSection(util.select().position(FLUME_SPOUT), Direction.SOUTH);
        scene.idle(10);
        scene.overlay().showText(100).text("Set a Waterfall Spout against the end of a flume. It is a narrow open-topped wooden channel that points away from the flume, cut off square at the front.")
            .pointAt(util.vector().centerOf(FLUME_SPOUT)).placeNearTarget().attachKeyFrame();
        scene.idle(110);

        scene.world().modifyBlockEntity(new BlockPos(3, 4, 7), ChannelEntity.class, part -> part.preview(318, 15, 0, -1, -1));
        scene.world().modifyBlockEntity(new BlockPos(3, 4, 6), ChannelEntity.class, part -> part.preview(318, 15, 0, -1, -1, 1));
        scene.world().modifyBlockEntity(FLUME_SPOUT, NozzleEntity.class, spout -> spout.preview(316, 15, SURFACE));
        scene.overlay().showText(110).text("A thin stream shoots out of the end and arcs down into the bath. It carries a fifth of what a flume does, and cools a little on the way. Anyone standing in the stream gets Lightness II for ten minutes.")
            .pointAt(util.vector().centerOf(FLUME_SPOUT.below())).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.world().showSection(util.select().fromTo(3, 4, 0, 3, 4, 1), Direction.SOUTH);
        scene.idle(8);
        scene.world().showSection(util.select().position(PIPE_SPOUT), Direction.NORTH);
        scene.idle(10);
        scene.world().modifyBlockEntity(PIPE_SPOUT, NozzleEntity.class, spout -> spout.preview(316, 15, SURFACE));
        scene.overlay().showText(110).text("A Create pipe fits the back of a spout the same way. Pumps push water through the pipe, so the spout can sit well above the source.")
            .pointAt(util.vector().centerOf(PIPE_SPOUT)).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.overlay().showText(110).text("Line up spouts for a row of streams. Each holds 200 mB and fills from the back. With spring acoustics on, you can hear the stream above a low wall.")
            .pointAt(util.vector().topOf(PIPE_SPOUT)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }
}
