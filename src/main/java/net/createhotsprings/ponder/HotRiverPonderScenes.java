package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.client.StreamFilmElement;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/** A hot river from its spring over a fall to the place where another spring joins it (the hot_river storyboard). */
public final class HotRiverPonderScenes {
    private static final BlockPos UPPER = new BlockPos(4, 4, 7);
    private static final BlockPos FALL = new BlockPos(4, 3, 5);
    private static final BlockPos LOWER = new BlockPos(4, 1, 0);
    private static final BlockPos TRIBUTARY = new BlockPos(7, 3, 2);

    private HotRiverPonderScenes() { }

    private static SpringData spring(Constituent mineral, float amount) {
        return new SpringData(Level.OVERWORLD, 0, 0, 343.15f, 6.6f, Map.of(mineral, amount));
    }

    public static void river(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("hot_river", "Hot rivers and hot spring waterfalls");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.8f);
        scene.setSceneOffsetY(-1);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(0, 1, 6, 8, 6, 8), Direction.DOWN);
        scene.idle(15);
        var steam = scene.effects().simpleParticleEmitter(ChannelEffects.STEAM.get(), new Vec3(0, 0.03, 0));
        var spray = scene.effects().simpleParticleEmitter(ChannelEffects.SPRAY.get(), new Vec3(0, 0.12, -0.05));
        scene.effects().emitParticles(util.vector().topOf(UPPER), steam, 1, 700);
        scene.overlay().showText(110)
            .text("Hot rivers rise from hot spring lakes and from some mountain springs in newly generated terrain.")
            .pointAt(util.vector().topOf(UPPER)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 5, 5, 5), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(6, 1, 3, 8, 5, 5), Direction.DOWN);
        scene.idle(15);
        scene.addInstruction(ponder -> ponder.addElement(StreamFilmElement.falls(new BoundingBox(0, 0, 3, 5, 5, 8), new BoundingBox(0, 0, 0, 5, 5, 8))));
        scene.effects().emitParticles(new Vec3(4.5, 1.95, 4.9), spray, 3, 560);
        scene.overlay().showText(140)
            .text("Hot rivers follow the land. At a drop they churn the pool below. Taller falls spread wider. "
                + "With spring acoustics on, turning keeps the same range. Sound carries over ridges, dulls behind walls and echoes in caves.")
            .pointAt(util.vector().blockSurface(FALL, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showControls(util.vector().topOf(LOWER), Pointing.DOWN, 90)
            .withItem(new ItemStack(HSItems.THERMOMETER.get()));
        scene.overlay().showText(120)
            .text("The water cools on its way, so scalding springs turn into comfortable baths downstream. Check with a thermometer before stepping in.")
            .pointAt(util.vector().topOf(LOWER)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().showSection(util.select().fromTo(6, 1, 0, 8, 5, 2), Direction.WEST);
        scene.idle(20);
        scene.addInstruction(ponder -> ponder.addElement(StreamFilmElement.falls(new BoundingBox(6, 0, 0, 8, 5, 2))));
        scene.overlay().showText(120)
            .text("Where streams from different springs meet, heat and minerals mix by flow. The spring type, effects, colour and cloudiness can change.")
            .pointAt(util.vector().topOf(TRIBUTARY)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        for (int z = 7; z >= 0; z--) {
            int snow = z >= 5 ? 5 : z == 4 ? 3 : 2;
            for (int x : new int[] { 2, 6, 1, 7 }) {
                if (x < 6 || z >= 4) {
                    scene.world().setBlock(new BlockPos(x, snow, z), Blocks.AIR.defaultBlockState(), false);
                }
            }
            scene.idle(4);
        }
        scene.overlay().showText(110)
            .text("The warmth keeps the banks clear of snow, further from the water where it is hotter.")
            .pointAt(util.vector().topOf(new BlockPos(2, 4, 6))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        var sulfur = MineralDeposit.lasting(spring(Constituent.HYDROGEN_SULFIDE, 25));
        var iron = MineralDeposit.lasting(spring(Constituent.FERROUS, 40));
        scene.addInstruction(ponder -> ponder.addElement(StreamFilmElement.crust(new BoundingBox(0, 0, 0, 8, 5, 8), (x, z) -> x >= 6 ? iron : sulfur)));
        scene.overlay().showText(130)
            .text("Minerals settle on the rock a river has always run over: rust from iron, yellow from sulfur and white from calcium and bicarbonate.")
            .pointAt(util.vector().topOf(new BlockPos(2, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.world().setBlock(new BlockPos(0, 2, 2), Blocks.AIR.defaultBlockState(), false);
        for (int x = 2; x >= 0; x--) {
            scene.world().destroyBlock(new BlockPos(x, 1, 2));
            scene.idle(6);
        }
        for (int x = 2; x >= 0; x--) {
            scene.world().setBlock(new BlockPos(x, 1, 2), HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(HotStreamBlock.SPILLED, true)
                .setValue(HotStreamBlock.AMOUNT, 5 + x), false);
            scene.idle(5);
        }
        scene.overlay().showText(130)
            .text("Dig into the banks or the bed and the water runs on as ordinary water does, as hot and as rich as the river. Close the gap and it dries up again.")
            .pointAt(util.vector().topOf(new BlockPos(1, 0, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }
}
