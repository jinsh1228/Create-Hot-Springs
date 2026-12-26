package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spa.ElectrodeBlock;
import net.createhotsprings.spa.JetNozzleBlock;
import net.createhotsprings.spa.StoneBathBlock;
import net.createhotsprings.spa.YumomiRackBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.ParticleEmitter;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The attractions of a bathhouse: yumomi, the jet bath, the electric bath, the sitting bath and the stone bath. */
public final class SpaPonderScenes {
    private SpaPonderScenes() { }

    private static CreateSceneBuilder open(SceneBuilder builder, String id, String title, float scale) {
        var scene = new CreateSceneBuilder(builder);
        scene.title(id, title);
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(scale);
        scene.showBasePlate();
        scene.idle(10);
        return scene;
    }

    private static void say(CreateSceneBuilder scene, int ticks, Vec3 at, String text) {
        scene.overlay().showText(ticks).text(text).pointAt(at).placeNearTarget().attachKeyFrame();
    }

    public static void yumomi(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "yumomi", "Cooling a bath by yumomi", .9f);
        scene.world().showSection(util.select().fromTo(1, 1, 0, 5, 2, 4), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, new BlockPos(1, 2, 2), 8500);
        var water = new Vec3(3.5, 2.95, 2.5);
        scene.effects().emitParticles(water, scene.effects().particleEmitterWithinBlockSpace(ChannelEffects.STEAM.get(), new Vec3(0, .02, 0)), 1, 260);
        say(scene, 110, water, "Water too hot to bathe in can be stirred with a Yumomi Board. No cold water is added, so its minerals stay as strong as they were.");
        scene.idle(120);
        scene.overlay().showControls(water, Pointing.DOWN, 80).rightClick().withItem(new ItemStack(HSItems.YUMOMI_BOARD.get()));
        ParticleEmitter spray = (level, x, y, z) -> {
            for (int i = -5; i <= 5; i++) {
                level.addParticle(ChannelEffects.SPRAY.get(), x, y, z + i * .1, .07, .13, 0);
            }
        };
        for (int stroke = 0; stroke < 5; stroke++) {
            scene.effects().emitParticles(water, spray, 1, 1);
            scene.idle(5);
            if (stroke == 1) {
                say(scene, 115, water, "Hold the board and right-click the water. One stroke cools a bath of 9,000 mB or less by 0.1 °C, a larger one by less.");
            }
            scene.idle(12);
        }
        scene.idle(55);
        say(scene, 100, water, "It cools nothing below 42 °C, nor water that keeps welling up from a vent.");
        scene.idle(110);
        scene.world().showSection(util.select().fromTo(2, 1, 5, 4, 2, 5), Direction.DOWN);
        scene.idle(15);
        var rack = new BlockPos(4, 2, 5);
        scene.overlay().showControls(util.vector().topOf(rack), Pointing.DOWN, 60).rightClick().withItem(new ItemStack(HSItems.YUMOMI_BOARD.get()));
        scene.idle(10);
        scene.world().modifyBlock(rack, state -> state.setValue(YumomiRackBlock.BOARDS, 1), false);
        say(scene, 110, util.vector().centerOf(rack), "A Yumomi Board Stand holds three boards. Right-click with a board to put it in and with an empty hand to take one out.");
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void jetBath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "jet_bath", "A jet bath", .9f);
        var spout = new BlockPos(0, 2, 3);
        var jet = new BlockPos(2, 2, 6);
        var mouth = new Vec3(2.5, 2 + JetNozzleBlock.NOZZLE_Y, 5.95);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 2, 6), Direction.DOWN);
        scene.idle(10);
        say(scene, 90, mouth, "Set Jet Bath Nozzles into the wall of a bath, facing the water.");
        scene.idle(100);
        BathPonderScenes.pour(scene, spout, 23000);
        scene.idle(15);
        foam(scene, spout);
        for (int x : new int[] {2, 4}) {
            ParticleEmitter stream = (level, px, py, pz) -> {
                for (int side = -1; side <= 1; side += 2) {
                    level.addParticle(ChannelEffects.JET_BUBBLE.get(), px + side * JetNozzleBlock.NOZZLE_X, py, pz, (level.random.nextDouble() - .5) * .05, 2.9,
                        -.1 - level.random.nextDouble() * .12);
                }
            };
            scene.effects().emitParticles(new Vec3(x + .5, mouth.y, 5.95), stream, 3, x == 2 ? 250 : 380);
        }
        say(scene, 110, mouth, "While the nozzles are under water, they blow the water of the bath out with air drawn into it. Its amount and temperature do not change.");
        scene.idle(120);
        say(scene, 110, new Vec3(3.5, 2.9, 4), "The stream reaches 2.5 blocks and pushes you gently. Within 2 blocks of the wall it grants Lightness.");
        scene.idle(120);
        scene.overlay().showControls(util.vector().topOf(jet), Pointing.DOWN, 60).rightClick();
        scene.world().modifyBlock(jet, state -> state.setValue(JetNozzleBlock.ENABLED, false), false);
        foam(scene, spout);
        say(scene, 90, mouth, "Right-click with an empty hand to stop it, and again to start it.");
        scene.idle(100);
        scene.markAsFinished();
    }

    /** The foam in front of the nozzles that blow; a scene has no ticking bath to find them. */
    private static void foam(CreateSceneBuilder scene, BlockPos pos) {
        scene.world().modifyBlockEntity(pos, BathSpoutBlockEntity.class, bath -> {
            double surface = bath.shape().surface(bath.water().amount());
            var fittings = net.createhotsprings.spa.BathFittings.survey(bath.getLevel(), bath.shape());
            bath.foamJets = fittings.jets().stream().filter(jet -> JetNozzleBlock.blows(bath.getLevel(), jet, surface)).toList();
            var cells = new java.util.HashMap<BlockPos, java.util.List<BlockPos>>();
            JetNozzleBlock.foamCells(bath.getLevel(), bath.foamJets, bath, surface).forEach(cell -> cells.put(cell, java.util.List.of()));
            bath.foamCells = cells;
        });
    }

    public static void electricBath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "electric_bath", "An electric bath", 1);
        var west = new BlockPos(1, 2, 3);
        var east = new BlockPos(5, 2, 3);
        var plate = new Vec3(4.95, 2.6, 3.5);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 2, 5), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, new BlockPos(3, 2, 5), 8300);
        say(scene, 100, plate, "Set two Electric Bath Plates into the walls of a bath, facing each other across 1 to 4 blocks of water.");
        scene.idle(110);
        say(scene, 130, plate, "Each right-click steps through weak (3 V), medium (5 V), strong (7 V), full (10 V) and off. Both plates change together.");
        scene.idle(50);
        for (int strength = 1; strength <= 2; strength++) {
            int set = strength;
            scene.overlay().showControls(util.vector().topOf(east), Pointing.DOWN, 20).rightClick();
            for (var pos : new BlockPos[] {west, east}) {
                scene.world().modifyBlock(pos, state -> state.setValue(ElectrodeBlock.STRENGTH, set), false);
            }
            if (strength == 1) {
                scene.idle(30);
            }
        }
        powerOn(scene, west, east);
        ParticleEmitter sparks = (level, x, y, z) -> {
            if (level.random.nextInt(5) == 0) {
                boolean left = level.random.nextBoolean();
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, left ? 2.1 : 4.9, y + level.random.nextDouble() * .4, 3.2 + level.random.nextDouble() * .6,
                    left ? .4 : -.4, .05, 0);
            }
        };
        scene.effects().emitParticles(new Vec3(3.5, 2.35, 3.5), sparks, 1, 120);
        say(scene, 110, new Vec3(3.5, 2.9, 3.5), "Power comes on three seconds after the last adjustment. Soaking between the plates grants Lightness, stronger at medium and strong.");
        scene.idle(120);
        for (var pos : new BlockPos[] {west, east}) {
            scene.world().modifyBlock(pos, state -> state.setValue(ElectrodeBlock.STRENGTH, 4).setValue(ElectrodeBlock.LIVE, false), false);
        }
        powerOn(scene, west, east);
        scene.effects().emitParticles(new Vec3(3.5, 2.4, 3.5), sparks, 5, 110);
        say(scene, 120, plate, "Full strength always gives a shock, and strong does so close to a plate. Iron, gold or chain armor makes it feel stronger.");
        scene.idle(130);
        for (var pos : new BlockPos[] {west, east}) {
            scene.world().modifyBlock(pos, state -> state.setValue(ElectrodeBlock.STRENGTH, 0).setValue(ElectrodeBlock.LIVE, false), false);
        }
        scene.overlay().showControls(util.vector().topOf(east), Pointing.DOWN, 60).rightClick().whileSneaking();
        say(scene, 110, plate, "Three minutes is the limit; after that you feel sluggish. Sneak and right-click to switch it off at once.");
        scene.idle(120);
        scene.markAsFinished();
    }

    private static void powerOn(CreateSceneBuilder scene, BlockPos west, BlockPos east) {
        scene.idle(ElectrodeBlock.START_TICKS);
        for (var pos : new BlockPos[] {west, east}) {
            scene.world().modifyBlock(pos, state -> state.setValue(ElectrodeBlock.LIVE, true), false);
        }
    }

    public static void sittingBath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "sitting_bath", "A sitting bath", .9f);
        var middle = new BlockPos(3, 3, 3);
        scene.world().showSection(util.select().fromTo(1, 1, 0, 5, 2, 3), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(2, 3, 3, 4, 3, 3), Direction.DOWN);
        scene.idle(10);
        say(scene, 90, util.vector().centerOf(middle), "A Sitting Bath is a seat with warm water running down its back. Set it on the rim of a bath or on the floor.");
        scene.idle(100);
        scene.world().showSection(util.select().fromTo(3, 1, 4, 3, 3, 6), Direction.NORTH);
        scene.idle(10);
        for (int z = 6; z >= 4; z--) {
            int grade = 6 - z;
            scene.world().modifyBlockEntity(new BlockPos(3, 3, z), ChannelEntity.class, flume -> flume.preview(314, 75, 0, -1, -1, grade));
            scene.idle(4);
        }
        say(scene, 110, new Vec3(3.5, 3.6, 4.5), "Bring the water in a flume from straight behind. Seats side by side share it, so one flume serves the row.");
        scene.idle(30);
        BathPonderScenes.pour(scene, new BlockPos(1, 2, 2), 3000);
        for (int x : new int[] {3, 2, 4}) {
            scene.world().modifyBlockEntity(new BlockPos(x, 3, 3), NozzleEntity.class, seat -> seat.preview(314, 10, 2.5f));
            scene.idle(5);
        }
        scene.idle(75);
        say(scene, 110, new Vec3(3.5, 3.1, 3), "Up to 2 mB a tick runs down the back, over the seat and off the front of each. A bath below catches it.");
        scene.idle(120);
        scene.overlay().showControls(util.vector().topOf(middle), Pointing.DOWN, 60).rightClick();
        say(scene, 120, util.vector().centerOf(middle), "Right-click to sit down. It counts as a gentle bath like a foot bath and never overheats you, but water that is too hot scalds.");
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void stoneBath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "stone_bath", "A stone bath", .85f);
        var foot = new BlockPos(2, 2, 2);
        for (int x = 0; x < 7; x++) {
            int grade = x;
            scene.world().modifyBlockEntity(new BlockPos(x, 0, 2), ChannelEntity.class, flume -> flume.preview(323, 75, 0, -1, -1, grade));
        }
        var under = new Vec3(3.5, .8, 2.5);
        ParticleEmitter hot = (level, px, py, pz) -> level.addParticle(ChannelEffects.STEAM.get(), px + level.random.nextDouble() * 7, py, pz, 0, .02, 0);
        scene.effects().emitParticles(new Vec3(0, .7, 2.5), hot, .5f, 220);
        say(scene, 100, under, "In a stone bath you lie on stone warmed from under the floor. Put the heat one or two blocks below the bed.");
        scene.idle(110);
        say(scene, 130, under, "Hot water in a flume warms the stone to its own temperature. A lit campfire or a magma block works too. The stone stops at 50 °C.");
        scene.idle(140);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 1, 6), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(2, 2, 2, 4, 2, 3), Direction.DOWN);
        scene.idle(10);
        scene.world().modifyBlocks(util.select().fromTo(2, 2, 2, 2, 2, 3).add(util.select().fromTo(4, 2, 2, 4, 2, 3)),
            state -> state.setValue(StoneBathBlock.WARM, true), false);
        ParticleEmitter warmth = (level, x, y, z) -> level.addParticle(ChannelEffects.STEAM.get(), x + level.random.nextDouble() * 3, y,
            z + level.random.nextDouble() * 2, 0, .008, 0);
        scene.effects().emitParticles(new Vec3(2, 2.5, 2), warmth, .25f, 330);
        scene.overlay().showControls(util.vector().topOf(foot), Pointing.DOWN, 60).rightClick();
        say(scene, 90, new Vec3(2.5, 2.45, 3), "At 40 °C or more the stone is ready. Right-click to lie down.");
        scene.idle(100);
        scene.world().showSection(util.select().fromTo(0, 2, 6, 6, 4, 6), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(6, 2, 1, 6, 4, 5), Direction.DOWN);
        scene.idle(15);
        say(scene, 110, new Vec3(3.5, 3.5, 5.9), "Closed in by walls and a ceiling, the room warms too and you sweat twice as fast. After a minute you feel Lightness.");
        scene.idle(120);
        scene.overlay().showControls(new Vec3(4.5, 2.6, 3), Pointing.DOWN, 60).withItem(new ItemStack(Items.MILK_BUCKET));
        say(scene, 110, new Vec3(4.5, 2.5, 3), "After three minutes you have sweated too much and overheat. Drink water or milk, or get off and rest.");
        scene.idle(120);
        scene.markAsFinished();
    }
}
