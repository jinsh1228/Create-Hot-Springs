package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.CreateHotSprings;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

public final class TimberPonderScenes {
    private TimberPonderScenes() {
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(CreateHotSprings.id(id));
    }

    public static void timber(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("timber", "Growing sugi and hinoki for wooden baths");
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(.75f);
        scene.showBasePlate();
        scene.idle(10);

        var sugi = new BlockPos(2, 1, 8);
        var hinoki = new BlockPos(7, 1, 8);
        scene.world().setBlock(sugi, block("sugi_sapling").defaultBlockState(), false);
        scene.world().setBlock(hinoki, block("hinoki_sapling").defaultBlockState(), false);
        scene.world().showSection(util.select().position(sugi).add(util.select().position(hinoki)), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Craft a spruce sapling with a poppy to get a sugi sapling.")
            .pointAt(util.vector().topOf(sugi)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110)
            .text("Craft a spruce sapling with a dandelion to get a hinoki sapling.")
            .pointAt(util.vector().topOf(hinoki)).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.overlay().showControls(util.vector().topOf(sugi), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(Items.BONE_MEAL));
        scene.overlay().showText(110)
            .text("Plant both on soil. Give them room to grow naturally or use bone meal.")
            .pointAt(util.vector().topOf(sugi)).placeNearTarget().attachKeyFrame();
        scene.idle(35);
        scene.world().setBlock(sugi, block("sugi_log").defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(0, 2, 6, 4, 8, 10), Direction.DOWN);
        scene.idle(20);
        scene.world().setBlock(hinoki, block("hinoki_log").defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(5, 2, 6, 9, 8, 10), Direction.DOWN);
        scene.idle(65);

        scene.world().showSection(util.select().fromTo(1, 1, 1, 9, 1, 4), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Craft the logs into planks or strip them with an axe. Build a wooden bath floor with an optional drain.")
            .pointAt(util.vector().topOf(new BlockPos(2, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().showSection(util.select().fromTo(1, 2, 1, 9, 2, 4), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(120)
            .text("Enclose each bath with wood and a spout facing inward. The interior must be at least 2 by 2 blocks.")
            .pointAt(util.vector().topOf(new BlockPos(6, 2, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        BathPonderScenes.pour(scene, new BlockPos(1, 2, 3), 4000);
        BathPonderScenes.pour(scene, new BlockPos(6, 2, 3), 4000);
        scene.idle(20);
        scene.overlay().showText(120)
            .text("Both woods work for wooden baths. Soaking in a wooden bath gives Luck I for five minutes after leaving.")
            .pointAt(util.vector().centerOf(new BlockPos(7, 2, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }
}
