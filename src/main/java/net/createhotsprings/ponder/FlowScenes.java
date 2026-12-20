package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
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

    private static void fill(CreateSceneBuilder scene, BlockPos pos, int amount, double kelvin) {
        scene.world().modifyBlockEntity(pos, BathSpoutBlockEntity.class, bath -> {
            bath.refreshShape();
            bath.pour(WaterTemperature.with(new FluidStack(Fluids.WATER, amount), kelvin), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    public static void pressure(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("pressure", "Flowing from a well");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(1, 1, 3, 1, 4, 3), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(100).text("Connect a wellhead down to bedrock with upright lightning rods or pipes.")
            .pointAt(util.vector().topOf(new BlockPos(1, 4, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(2, 1, 3, 5, 4, 3), Direction.DOWN);
        scene.idle(12);
        for (int x = 2; x <= 4; x++) {
            int drop = x == 4 ? -1 : 0;
            scene.world().modifyBlockEntity(new BlockPos(x, 4, 3), ChannelEntity.class,
                channel -> channel.preview(343, 16, drop, -1, -1));
            scene.idle(9);
        }
        scene.overlay().showText(135).text("Face an ordinary flume away from the well. Pressure feeds it without power.")
            .pointAt(util.vector().topOf(new BlockPos(2, 4, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(145);
        var end = new BlockPos(4, 4, 3);
        scene.world().modifyBlockEntity(end, ChannelEntity.class, ChannelEntity::previewRim);
        scene.overlay().showText(96).text("A closed end holds 2,000 mB. Any excess splashes over the rim and is lost.")
            .pointAt(util.vector().topOf(end)).placeNearTarget().attachKeyFrame();
        scene.idle(106);
        scene.world().modifyBlock(end, state -> state.setValue(net.createhotsprings.flow.FlumePorts.FRONT, true), false);
        scene.world().modifyBlockEntity(end, ChannelEntity.class, channel -> channel.preview(343, 16, 3, -1, -1));
        scene.world().modifyBlockEntity(new BlockPos(5, 1, 3), ChannelEntity.class,
            channel -> channel.preview(333, 16, -1, -1, -1));
        scene.overlay().showText(120).text("Right-click a free end with a Flume Paddle to open a waterfall.")
            .pointAt(util.vector().topOf(end)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void slopes(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("slopes", "Descending flumes");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        for (int z : new int[]{2, 4}) {
            for (int x = 1; x <= 5; x++) {
                scene.world().showSection(util.select().fromTo(x, 1, z, x, 3, z), Direction.DOWN);
                var pos = new BlockPos(x, x == 1 ? 3 : 2, z);
                scene.world().modifyBlockEntity(pos, ChannelEntity.class, part -> part.preview(328, 15, 0, -1, -1));
                scene.idle(8);
            }
            String instruction = z == 2 ? "Place a sloped flume one block lower, facing downstream."
                : "Place two half slopes on the same level, upstream first. Right-click to swap upper and lower.";
            scene.overlay().showText(125).text(instruction)
                .pointAt(util.vector().topOf(new BlockPos(2, 2, z))).placeNearTarget().attachKeyFrame();
            scene.idle(135);
        }
        scene.markAsFinished();
    }

    public static void flumes(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var gate = new BlockPos(3, 4, 5);
        scene.title("flumes", "Gravity-fed hot springs");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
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
        scene.world().modifyBlockEntity(gate.east(), ChannelEntity.class, part -> part.preview(344, 20, -1, 0, 0));
        for (int x = 4; x <= 6; x++) {
            int drop = x == 6 ? 3 : 0;
            for (int z : new int[]{4, 6}) {
                scene.world().modifyBlockEntity(new BlockPos(x, 4, z), ChannelEntity.class, part -> part.preview(340, 10, drop, -1, -1));
            }
            scene.idle(10);
        }
        scene.idle(35);
        scene.overlay().showText(125).text("Right-click a flume to split the flow. Build parallel runs. Drop one block after seven level connections.")
            .pointAt(util.vector().topOf(gate.east())).placeNearTarget().attachKeyFrame();
        scene.idle(135);
        var pool = new BlockPos(7, 1, 4);
        scene.world().setBlock(pool, HSBlocks.POOL_INLET.get().defaultBlockState(), false);
        scene.overlay().showText(130).text("Open the end with a Flume Paddle. Water cools as it falls. A larger drop or a stronger flow throws up more spray.")
            .pointAt(util.vector().topOf(pool)).placeNearTarget().attachKeyFrame();
        for (int i = 0; i < 9; i++) {
            fill(scene, pool, 1000, 318);
            scene.idle(9);
        }
        scene.idle(55);
        scene.markAsFinished();
    }

    public static void heater(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var pos = new BlockPos(2, 2, 2);
        scene.title("heater", "Reheating spring water");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(1, 1, 2, 3, 1, 2), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100).text("Set a furnace between two bricks, across the flow.")
            .pointAt(util.vector().topOf(pos.below())).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(2, 2, 1, 2, 2, 3), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(110).text("Place the Spring Heater on the furnace, facing downstream. Right-click it with coal or charcoal.")
            .pointAt(util.vector().topOf(pos)).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntity(pos.north(), ChannelEntity.class, part -> part.preview(287, 10, 0, -1, -1));
        scene.idle(40);
        scene.world().modifyBlock(pos, state -> state.setValue(ChannelBlock.LIT, true), false);
        scene.idle(80);
        scene.overlay().showText(120).text("Choose a target with an empty hand. The outlet opens at that temperature. Check the bath before entering.")
            .pointAt(util.vector().topOf(pos.south())).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntity(pos.south(), ChannelEntity.class, part -> part.preview(314.15, 10, 0, -1, -1));
        scene.idle(130);
        scene.markAsFinished();
    }
}
