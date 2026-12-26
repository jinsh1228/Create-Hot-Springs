package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class MeterPonderScenes {
    /** The simple spring the scene's pool holds. */
    private static final SpringData SPRING = new SpringData(Level.OVERWORLD, 0, 0, 345.15f, 6.6f,
        java.util.Map.of(Constituent.SODIUM, 80f, Constituent.CHLORIDE, 100f));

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
            .text("Right-click with a Spring Analyzer to see the spring type, pH and dissolved constituents in chat, and to get an analysis sheet of that water.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(120)
            .text("Both tools are reusable. They work on natural pools and baths, including mixed water, without taking water.")
            .pointAt(water).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        // The wall stands behind the pool, so the board on it faces the viewer. Seen from the front, a board's left is to the east.
        var left = new BlockPos(4, 2, 5);
        var right = left.west();
        scene.world().showSection(util.select().fromTo(right.getX(), 1, left.getZ() + 1, left.getX(), left.getY(), left.getZ() + 1), Direction.DOWN);
        scene.idle(10);
        var blank = HSBlocks.NOTICE_BOARD.get().defaultBlockState().setValue(NoticeBoardBlock.FACING, Direction.NORTH);
        scene.world().setBlock(left, blank.setValue(NoticeBoardBlock.PART, NoticeBoardBlock.Part.LEFT), false);
        scene.world().setBlock(right, blank.setValue(NoticeBoardBlock.PART, NoticeBoardBlock.Part.RIGHT), false);
        scene.world().showSection(util.select().fromTo(right, left), Direction.SOUTH);
        scene.idle(10);
        var face = util.vector().blockSurface(left, Direction.NORTH).add(-.5, 0, 0);
        // The controls sit over the board, not on it, so the table stays in view.
        var above = face.add(0, .8, 0);
        scene.overlay().showText(130)
            .text("Hang a report board on a wall from the bottom left. The board sets the size: the Report Board 2×1, the Large Report Board 4×2, the Portrait Analysis Board 2×3 and the Large Portrait Analysis Board 3×4.")
            .pointAt(face).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showControls(above, Pointing.DOWN, 60).rightClick().withItem(new ItemStack(HSItems.ANALYSIS_SHEET.get()));
        scene.idle(10);
        scene.world().modifyBlockEntity(left, NoticeBoardBlockEntity.class, board -> board.setReport(new SpringWaterReading(345.15, SPRING)));
        scene.overlay().showText(120)
            .text("Right-click the board with the analysis sheet to show its table on the wall. Another sheet replaces it.")
            .pointAt(face).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(above, Pointing.DOWN, 100).rightClick().withItem(new ItemStack(Blocks.SPRUCE_PLANKS));
        scene.idle(10);
        scene.world().modifyBlockEntity(left, NoticeBoardBlockEntity.class, board -> board.setBackground(Blocks.SPRUCE_PLANKS.defaultBlockState()));
        scene.overlay().showText(140)
            .text("Right-click the report with a solid block to copy its texture. Sneak and right-click empty-handed to reset.")
            .pointAt(face).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showControls(above, Pointing.DOWN, 100).rightClick().withItem(new ItemStack(Items.WHITE_DYE));
        scene.idle(10);
        scene.world().modifyBlockEntity(left, NoticeBoardBlockEntity.class, board -> board.setInk(DyeColor.WHITE));
        scene.overlay().showText(130)
            .text("Right-click with any of the 16 dyes to change just the lettering. Black is the default.")
            .pointAt(face).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }
}
