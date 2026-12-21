package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.sauna.SaunaStoveBlock;
import net.createhotsprings.sauna.SaunaThermometerBlock;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The sauna (the "sauna" storyboard: a 3x3 spruce room with a stove, a thermometer and a rest chair outside). */
public final class SaunaPonderScenes {
    private static final BlockPos STOVE = new BlockPos(3, 1, 4);
    private static final BlockPos THERMOMETER = new BlockPos(2, 2, 3);
    private static final BlockPos CHAIR = new BlockPos(8, 1, 3);

    private SaunaPonderScenes() { }

    private static void reading(CreateSceneBuilder scene, int level, boolean lit) {
        scene.world().modifyBlock(STOVE, state -> state.setValue(SaunaStoveBlock.LIT, lit), false);
        scene.world().modifyBlock(THERMOMETER, state -> state.setValue(SaunaThermometerBlock.LEVEL, level), false);
    }

    /** The back and west walls, the stove and the thermometer: the room seen from the open south east. */
    private static void cutaway(CreateSceneBuilder scene, SceneBuildingUtil util) {
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 2, 1), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 1, 2, 5), Direction.DOWN);
        scene.world().showSection(util.select().position(STOVE), Direction.DOWN);
        scene.world().showSection(util.select().position(THERMOMETER), Direction.DOWN);
    }

    public static void sauna(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("sauna", "Building a sauna");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        cutaway(scene, util);
        scene.idle(10);
        scene.overlay().showText(90).text("Close in a small room and put a sauna stove inside. The smaller the room, the hotter it gets.")
            .pointAt(util.vector().centerOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(STOVE), net.createmod.catnip.math.Pointing.DOWN, 50)
            .withItem(new ItemStack(Items.COAL));
        scene.idle(10);
        reading(scene, 1, true);
        scene.overlay().showText(90).text("Feed it any fuel. Above 60 °C the room is a sauna; it takes a few minutes to warm up.")
            .pointAt(util.vector().centerOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        reading(scene, 4, true);
        scene.idle(30);
        reading(scene, 7, true);
        scene.idle(40);
        scene.overlay().showText(100).text("The sauna thermometer on the wall shows the heat of the room. Use it to read the exact temperature and humidity.")
            .pointAt(util.vector().centerOf(THERMOMETER)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().topOf(STOVE), net.createmod.catnip.math.Pointing.DOWN, 50)
            .withItem(new ItemStack(Items.WATER_BUCKET));
        scene.idle(10);
        scene.effects().emitParticles(util.vector().topOf(STOVE), scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, net.minecraft.world.phys.Vec3.ZERO), 20, 3);
        scene.overlay().showText(100).text("Throw water on the hot stones for löyly: steam raises the humidity and the heat you feel.")
            .pointAt(util.vector().topOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(5, 1, 1, 5, 2, 5), Direction.WEST);
        scene.world().showSection(util.select().fromTo(1, 1, 5, 4, 2, 5), Direction.NORTH);
        scene.world().showSection(util.select().fromTo(1, 3, 1, 5, 3, 5), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(100).text("Without a ceiling or with a vent the heat escapes. Stay too long and you overheat.")
            .pointAt(util.vector().centerOf(new BlockPos(3, 3, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    public static void totonou(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("totonou", "Totonou: sauna, cold bath, rest");
        scene.configureBasePlate(0, 0, 10);
        scene.scaleSceneView(.6f);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        reading(scene, 7, true);
        cutaway(scene, util);
        scene.world().showSection(util.select().position(CHAIR), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(90).text("1. Sweat in the sauna until you have taken in enough heat, about a minute at 60 °C or more.")
            .pointAt(util.vector().centerOf(THERMOMETER)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(110).text("2. Cool down in cold water for ten seconds: a bath of 25 °C or less. Plain water and cold springs both work.")
            .pointAt(util.vector().centerOf(new BlockPos(5, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("3. Sit in a rest chair under the open sky for fifteen seconds. Standing does not count.")
            .pointAt(util.vector().centerOf(CHAIR)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Totonou! You heal slowly and move a little faster for five minutes. Going back into the sauna starts the round again.")
            .pointAt(util.vector().topOf(CHAIR)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }
}
