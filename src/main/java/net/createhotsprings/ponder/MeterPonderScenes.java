package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.registry.HSItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

public final class MeterPonderScenes {
    private MeterPonderScenes() {
    }

    public static void meters(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("meters", "Measuring hot spring water");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 1, 5), Direction.DOWN);
        scene.idle(20);
        NaturalPoolPonderScenes.pour(scene, 9000, 345.15);
        scene.idle(20);
        var water = util.vector().topOf(new BlockPos(3, 1, 3));
        scene.overlay().showControls(water, Pointing.DOWN, 90).rightClick().withItem(new ItemStack(HSItems.THERMOMETER.get()));
        scene.overlay().showText(120)
            .text("Hold a Thermometer in your main hand and right-click the water to read its current temperature in Celsius.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(water, Pointing.DOWN, 90).rightClick().withItem(new ItemStack(HSItems.SPRING_ANALYZER.get()));
        scene.overlay().showText(120)
            .text("Right-click with a Spring Analyzer to see the spring type, pH and dissolved constituents in chat.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(120)
            .text("Both tools are reusable. They work on natural pools and baths, including mixed water, without taking water.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(water, Pointing.DOWN, 100).rightClick().withItem(new ItemStack(HSItems.NOTICE_BOARD.get()));
        scene.overlay().showText(130)
            .text("Keep a blank board in your off hand and right-click the water with the Spring Analyzer to print a report. The board you hold sets the size: the Notice Board and Report Board print 2×1, the Large Report Board 4×2, the Portrait Analysis Board 2×3 and the Large Portrait Analysis Board 3×4.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(120)
            .text("Hang the board from the bottom left to read all the details on the wall.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(water, Pointing.DOWN, 100).rightClick()
            .withItem(new ItemStack(net.minecraft.world.level.block.Blocks.BIRCH_PLANKS));
        scene.overlay().showText(140)
            .text("Right-click the report with a solid block to copy its texture. Sneak and right-click empty-handed to reset.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showControls(water, Pointing.DOWN, 100).rightClick()
            .withItem(new ItemStack(net.minecraft.world.item.Items.WHITE_DYE));
        scene.overlay().showText(130)
            .text("Right-click with any of the 16 dyes to change just the lettering. Black is the default.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }
}
