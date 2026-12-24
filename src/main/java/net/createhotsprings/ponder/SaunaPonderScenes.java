package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.block.YuokeBlock;
import net.createhotsprings.decor.FaucetBlock;
import net.createhotsprings.item.YuokeItem;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.sauna.SaunaStoveBlock;
import net.createhotsprings.sauna.SaunaThermometerBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The sauna (the "sauna" storyboard: a spruce room with two tiers of benches, a stove, a thermometer and a rest chair outside). */
public final class SaunaPonderScenes {
    private static final BlockPos STOVE = new BlockPos(5, 1, 2);
    private static final BlockPos THERMOMETER = new BlockPos(4, 3, 2);
    private static final BlockPos LOW_BENCH = new BlockPos(3, 1, 3);
    private static final BlockPos HIGH_BENCH = new BlockPos(2, 2, 3);
    private static final BlockPos CHAIR = new BlockPos(9, 1, 3);
    private static final BlockPos LADLE = new BlockPos(4, 1, 2);
    private static final BlockPos SHOWER = new BlockPos(8, 3, 2);
    private static final BlockPos PAIL = new BlockPos(7, 1, 2);

    private SaunaPonderScenes() { }

    private static void reading(CreateSceneBuilder scene, int level, boolean lit, int heat) {
        scene.world().modifyBlock(STOVE, state -> state.setValue(SaunaStoveBlock.LIT, lit).setValue(SaunaStoveBlock.HEAT, heat), false);
        scene.world().modifyBlock(THERMOMETER, state -> state.setValue(SaunaThermometerBlock.LEVEL, level), false);
    }

    /** The back and west walls, the benches, the stove and the thermometer: the room seen from the open south east. */
    private static void cutaway(CreateSceneBuilder scene, SceneBuildingUtil util) {
        scene.world().showSection(util.select().fromTo(1, 1, 1, 6, 3, 1), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 1, 3, 5), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 3, 2, 4), Direction.DOWN);
        scene.world().showSection(util.select().position(STOVE), Direction.DOWN);
        scene.world().showSection(util.select().position(THERMOMETER), Direction.DOWN);
    }

    /** The burst of löyly: a thick column off the stones and a bank that rolls out above it, as client/LoylyBurst makes in the world. */
    private static void steam(CreateSceneBuilder scene, SceneBuildingUtil util) {
        var stones = util.vector().topOf(STOVE);
        scene.effects().emitParticles(stones, (level, x, y, z) -> {
            var random = level.random;
            level.addParticle(ParticleTypes.CLOUD, x + (random.nextDouble() - .5) * .5, y, z + (random.nextDouble() - .5) * .5,
                (random.nextDouble() - .5) * .08, .08 + random.nextDouble() * .14, (random.nextDouble() - .5) * .08);
        }, 9, 30);
        scene.effects().emitParticles(stones.add(0, 1.8, 0), (level, x, y, z) -> {
            var random = level.random;
            double way = random.nextDouble() * Math.PI * 2;
            double speed = .08 + random.nextDouble() * .14;
            level.addParticle(ParticleTypes.CLOUD, x + (random.nextDouble() - .5) * .6, y - random.nextDouble() * .3,
                z + (random.nextDouble() - .5) * .6, Math.cos(way) * speed, 0, Math.sin(way) * speed);
        }, 5, 60);
    }

    public static void sauna(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("sauna", "Building a sauna");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.75f);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        cutaway(scene, util);
        scene.idle(10);
        scene.overlay().showText(100).text("Close in a room and put a sauna stove inside. The smaller the room, the hotter it gets. Wooden walls hold the heat; stone and glass let it out.")
            .pointAt(util.vector().centerOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().topOf(STOVE), Pointing.DOWN, 50).withItem(new ItemStack(Items.COAL));
        scene.idle(10);
        reading(scene, 1, true, 0);
        scene.overlay().showText(100).text("Feed it any fuel, by hand or with a hopper. The fire heats the stones and the stones heat the room. From 60 °C it is a sauna.")
            .pointAt(util.vector().centerOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        reading(scene, 4, true, 1);
        scene.idle(35);
        reading(scene, 7, true, 2);
        scene.idle(45);
        scene.overlay().showText(90).text("The sauna thermometer on the wall shows the heat of the room. Use it to read the exact temperature and humidity.")
            .pointAt(util.vector().centerOf(THERMOMETER)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showOutlineWithText(util.select().fromTo(2, 2, 2, 2, 2, 4), 100).colored(PonderPalette.RED)
            .text("Sit on a sauna bench to sweat more. Hot air rises, so the upper bench is the hottest place.")
            .pointAt(util.vector().topOf(HIGH_BENCH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().topOf(STOVE), Pointing.DOWN, 50).withItem(new ItemStack(HSItems.SAUNA_LADLE.get()));
        scene.idle(10);
        steam(scene, util);
        scene.overlay().showText(110).text("Pour water on the hot stones with a ladle for löyly. A cloud of steam bursts up: it raises the humidity and the heat you feel, but too much water cools the stones.")
            .pointAt(util.vector().topOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().showSection(util.select().position(LADLE), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80).text("The ladle can be set down on a block. An empty hand picks it up again.")
            .pointAt(util.vector().centerOf(LADLE)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(LOW_BENCH), Pointing.DOWN, 60).withItem(new ItemStack(HSItems.TOWEL.get()));
        scene.idle(10);
        scene.effects().emitParticles(util.vector().centerOf(4, 2, 3), scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(-.12, .02, 0)), 3, 12);
        scene.overlay().showText(100).text("Swing a dry towel in the steam to fan it: for thirty seconds everybody in the room gets warm faster.")
            .pointAt(util.vector().centerOf(4, 2, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(6, 1, 2, 6, 3, 5), Direction.WEST);
        scene.world().showSection(util.select().fromTo(2, 1, 5, 5, 3, 5), Direction.NORTH);
        scene.world().showSection(util.select().fromTo(1, 4, 1, 6, 4, 5), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(100).text("Without a ceiling or with a vent the heat escapes. Stay too long and you overheat. A drink lets you stay longer.")
            .pointAt(util.vector().centerOf(new BlockPos(3, 4, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    public static void totonou(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("totonou", "Totonou: sauna, cold bath, rest");
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(.6f);
        scene.showBasePlate();
        scene.rotateCameraY(180);
        reading(scene, 7, true, 2);
        cutaway(scene, util);
        scene.world().showSection(util.select().position(CHAIR), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(100).text("Sweat in the sauna until the gauge on the left of the screen passes its first mark, about a minute. Leave before the second.")
            .pointAt(util.vector().topOf(HIGH_BENCH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        // The shower stands on a length of wall beside the room, with a pail under it.
        scene.world().showSection(util.select().fromTo(7, 1, 1, 8, 3, 1), Direction.DOWN);
        scene.world().showSection(util.select().position(SHOWER).add(util.select().position(PAIL)), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(110).text("The sauna leaves you sweaty. Rinse under a shower, or pour a bath pail over yourself, before the cold bath.")
            .pointAt(util.vector().centerOf(SHOWER)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Cool down in cold water for ten seconds: a bath of 25 °C or less, or simply water, in a pool, a river or the sea. Cold springs work too.")
            .pointAt(util.vector().centerOf(new BlockPos(6, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Sit in a rest chair under the open sky for fifteen seconds. Standing does not count.")
            .pointAt(util.vector().centerOf(CHAIR)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Totonou! You heal slowly and move a little faster for five minutes or more. A thorough sauna and water below 10 °C make it last longer.")
            .pointAt(util.vector().topOf(CHAIR)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Go round again within twenty minutes for a second and a third set. Each one makes the effect stronger.")
            .pointAt(util.vector().topOf(STOVE)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void kakeyu(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("kakeyu", "Rinsing off with a bath pail");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.9f);
        scene.showBasePlate();
        var water = new BlockPos(4, 1, 2);
        var faucet = new BlockPos(2, 2, 4);
        var under = new BlockPos(2, 1, 4);
        var floor = new BlockPos(1, 1, 2);
        var shower = new BlockPos(5, 3, 4);
        scene.world().showSection(util.select().fromTo(3, 1, 0, 6, 1, 3), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(water), Pointing.DOWN, 50).rightClick().withItem(new ItemStack(HSItems.YUOKE.get()));
        scene.overlay().showText(100).text("The bath pail scoops water: use it on water, a bath, a hot river or a cauldron.")
            .pointAt(util.vector().topOf(water)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        var pail = util.vector().centerOf(floor).add(0, 1.6, 0);
        scene.overlay().showControls(pail, Pointing.DOWN, 40).rightClick().withItem(YuokeItem.holding(YuokeBlock.Water.COLD));
        scene.idle(10);
        scene.effects().emitParticles(pail, scene.effects().simpleParticleEmitter(ParticleTypes.FALLING_WATER, Vec3.ZERO), 4, 20);
        scene.overlay().showText(110).text("Use it again to pour it over yourself. Like a shower, this washes off the sweat of a sauna.")
            .pointAt(pail).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().setBlock(floor, HSBlocks.YUOKE.get().defaultBlockState().setValue(YuokeBlock.WATER, YuokeBlock.Water.COLD), false);
        scene.world().showSection(util.select().position(floor), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(120).text("An empty pail is set down on any block, a full one while sneaking. An empty hand pours a full one over you and picks an empty one up.")
            .pointAt(util.vector().centerOf(floor)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().showSection(util.select().fromTo(1, 1, 5, 6, 3, 5), Direction.DOWN);
        scene.world().showSection(util.select().position(faucet).add(util.select().position(under)).add(util.select().position(shower)), Direction.NORTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().centerOf(faucet), Pointing.DOWN, 40).rightClick();
        scene.world().modifyBlock(faucet, state -> state.setValue(FaucetBlock.OPEN, true), false);
        scene.world().modifyBlock(under, state -> state.setValue(YuokeBlock.WATER, YuokeBlock.Water.COLD), false);
        scene.overlay().showText(100).text("A running faucet fills a pail held to it, or one set under it.")
            .pointAt(util.vector().centerOf(faucet)).placeNearTarget().attachKeyFrame();
        scene.idle(FaucetBlock.RUN_TICKS);
        scene.world().modifyBlock(faucet, state -> state.setValue(FaucetBlock.OPEN, false), false);
        scene.idle(10);
        scene.markAsFinished();
    }
}
