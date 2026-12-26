package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.world.item.ItemStack;
import net.createmod.catnip.math.Pointing;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.flow.FlumeSupportBlock;
import net.createhotsprings.spring.WaterTemperature;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class FlowScenes {
    private FlowScenes() { }

    /** What the natural pool in the scenes has left on its rim: white carbonate scale. */
    private static final net.createhotsprings.spring.SpringData NATURAL = new net.createhotsprings.spring.SpringData(
        net.minecraft.world.level.Level.OVERWORLD, 0, 0, 345.15f, 6.8f, java.util.Map.of(net.createhotsprings.spring.Constituent.CALCIUM, 120f,
        net.createhotsprings.spring.Constituent.HYDROGEN_CARBONATE, 600f));

    private static void fill(CreateSceneBuilder scene, BlockPos pos, int amount, double kelvin) {
        scene.world().modifyBlockEntity(pos, BathSpoutBlockEntity.class, bath -> {
            bath.refreshShape();
            bath.pour(WaterTemperature.with(new FluidStack(Fluids.WATER, amount), kelvin), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    public static void slopes(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("slopes", "Descending flumes");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(1.12f);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        for (int z : new int[]{2, 4}) {
            int firstFlat = z == 2 ? 3 : 4;
            for (int x = 0; x <= 5; x++) {
                scene.world().showSection(util.select().fromTo(x, 1, z, x, 3, z), Direction.DOWN);
                var pos = new BlockPos(x, x <= 1 ? 3 : 2, z);
                int grade = x <= 1 ? x : Math.max(0, x - firstFlat);
                boolean downstream = x >= firstFlat;
                scene.world().modifyBlockEntity(pos, ChannelEntity.class, part -> {
                    part.preview(328, 15, 0, -1, -1, grade);
                    if (downstream) {
                        part.previewRunoff(z == 2 ? 1 : .5f);
                    }
                });
                scene.idle(8);
            }
            String instruction = z == 2 ? "Stand downstream, face upstream, and place a sloped flume one block lower."
                : "Place two half slopes on the same level, upstream first. Right-click to swap upper and lower.";
            scene.overlay().showText(125).text(instruction)
                .pointAt(util.vector().topOf(new BlockPos(2, 2, z))).placeNearTarget().attachKeyFrame();
            scene.idle(135);
        }
        scene.overlay().showText(100).text("Water speeds up downhill. Steeper slopes and larger flows make it whiter. The foam fades gradually on the level.")
            .independent(20).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    public static void fittings(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("flume_fittings", "Flume supports and lids");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        var row = util.select().fromTo(4, 4, 4, 6, 4, 4);
        scene.world().showSection(row, Direction.DOWN);
        scene.world().modifyBlock(new BlockPos(6, 4, 4), state -> state.setValue(FlumePorts.FRONT, true), false);
        for (int x = 4; x <= 6; x++) {
            int grade = x - 4;
            int drop = x == 6 ? 3 : 0;
            scene.world().modifyBlockEntity(new BlockPos(x, 4, 4), ChannelEntity.class, part -> part.preview(340, 10, drop, -1, -1, grade));
        }
        scene.idle(20);
        var parts = new FlumeSupportBlock.Part[] {FlumeSupportBlock.Part.BASE, FlumeSupportBlock.Part.MIDDLE, FlumeSupportBlock.Part.TOP};
        for (int y = 1; y <= 3; y++) {
            var pos = new BlockPos(5, y, 4);
            scene.world().setBlock(pos, HSBlocks.FLUME_SUPPORT.get().defaultBlockState().setValue(FlumeSupportBlock.PART, parts[y - 1])
                .setValue(FlumeSupportBlock.AXIS, Direction.Axis.X), false);
            scene.world().showSection(util.select().position(pos), Direction.UP);
            scene.idle(6);
        }
        scene.overlay().showText(130).text("Stack Flume Supports up to the height of the flume. A single support has both its stone foot and its wooden cradle; in a taller stack the foot stays at the bottom, the cradle at the top and braced timber between.")
            .pointAt(util.vector().centerOf(new BlockPos(5, 2, 4))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showControls(util.vector().topOf(new BlockPos(4, 4, 4)), Pointing.DOWN, 40).rightClick()
            .withItem(new ItemStack(HSItems.FLUME_LID.get()));
        scene.idle(15);
        for (int x = 4; x <= 6; x++) {
            scene.world().modifyBlockEntity(new BlockPos(x, 4, 4), ChannelEntity.class, ChannelEntity::previewLid);
            scene.idle(8);
        }
        scene.overlay().showText(130).text("Use a Flume Lid to keep heat in and stop steam and snow melt. You can see the current through an open end. Sneak and right-click with an empty main hand to remove the lid. Leave the trough under a fall open, as falling water knocks the lid off.")
            .independent(65).attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    public static void flumes(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var gate = new BlockPos(3, 4, 5);
        scene.title("flumes", "Gravity-fed hot springs");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        scene.world().modifyBlockEntity(new BlockPos(0, 4, 5), BathSpoutBlockEntity.class, vent -> {
            vent.refreshShape();
            vent.deposit().settle(NATURAL);
        });
        scene.world().showSection(util.select().fromTo(0, 1, 3, 3, 4, 7), Direction.DOWN);
        scene.idle(18);
        fill(scene, new BlockPos(0, 4, 5), 6000, 345.15);
        scene.overlay().showText(100).text("Replace a rim block with a Sluice Gate facing away from the pool. Leave the Spring Vent in place.")
            .pointAt(util.vector().topOf(gate)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(4, 4, 4, 6, 4, 6), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(6, 1, 3, 10, 1, 7), Direction.UP);
        scene.idle(12);
        scene.overlay().showText(115).text("Right-click with an empty hand to raise the board. Sneak to lower it. A slower stream cools more.")
            .pointAt(util.vector().topOf(gate)).placeNearTarget().attachKeyFrame();
        for (int i = 1; i <= 4; i++) {
            int opening = i;
            scene.world().modifyBlock(gate, state -> state.setValue(ChannelBlock.OPENING, opening), false);
            scene.world().modifyBlockEntity(gate, ChannelEntity.class, part -> part.preview(345, opening * 5, 0, -1, -1));
            scene.idle(14);
        }
        scene.world().modifyBlockEntity(gate.east(), ChannelEntity.class, part -> part.preview(344, 20, -1, 0, 0, 1));
        for (int x = 4; x <= 6; x++) {
            int grade = x - 2;
            int drop = x == 6 ? -1 : 0;
            for (int z : new int[]{4, 6}) {
                scene.world().modifyBlockEntity(new BlockPos(x, 4, z), ChannelEntity.class, part -> part.preview(340, 10, drop, -1, -1, grade));
            }
            scene.idle(10);
        }
        scene.idle(35);
        scene.overlay().showText(125).text("Follow the ripples around the corners into both branches. Level flumes connect on all four sides. Cut unwanted links with the Flume Wrench. Drop one block after seven level connections.")
            .independent(20).attachKeyFrame();
        scene.idle(135);
        var pool = new BlockPos(7, 1, 4);
        scene.world().setBlock(pool, HSBlocks.POOL_INLET.get().defaultBlockState(), false);
        for (int z : new int[]{4, 6}) {
            var end = new BlockPos(6, 4, z);
            scene.overlay().showControls(util.vector().topOf(end), Pointing.DOWN, 25).rightClick().withItem(new ItemStack(HSItems.FLUME_PADDLE.get()));
            scene.world().modifyBlock(end, state -> state.setValue(FlumePorts.FRONT, true), false);
            scene.world().modifyBlockEntity(end, ChannelEntity.class, part -> part.preview(340, 10, 3, -1, -1, 4));
            scene.idle(12);
        }
        scene.overlay().showText(130).text("Open the end with a Flume Paddle. Water cools as it falls. A stronger flow makes a wider sheet, and a longer drop turns more of it white.")
            .pointAt(util.vector().topOf(pool)).placeNearTarget().attachKeyFrame();
        for (int i = 0; i < 9; i++) {
            fill(scene, pool, 1000, 318);
            scene.idle(9);
        }
        scene.idle(55);
        var below = new BlockPos(7, 2, 4);
        for (var pos : new BlockPos[] {below, below.east()}) {
            int grade = pos.getX() - below.getX();
            scene.world().setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST)
                .setValue(FlumePorts.FRONT, true).setValue(FlumePorts.BACK, grade > 0), false);
            scene.world().showSection(util.select().position(pos), Direction.DOWN);
            scene.world().modifyBlockEntity(pos, ChannelEntity.class, part -> {
                part.preview(335, 10, grade, -1, -1, grade);
                part.previewImpact(2);
            });
        }
        scene.world().modifyBlockEntity(new BlockPos(6, 4, 4), ChannelEntity.class, part -> part.preview(340, 10, 2, -1, -1, 4));
        scene.overlay().showText(120).text("Leave the receiving flume uncovered. It catches the stream even across the fall. More water and a longer drop leave a longer trail of foam downstream.")
            .independent(20).attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }
}
