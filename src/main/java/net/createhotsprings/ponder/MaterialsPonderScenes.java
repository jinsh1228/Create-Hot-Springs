package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.decor.FaucetBlock;
import net.createhotsprings.decor.LockerBlock;
import net.createhotsprings.decor.OnsenSignBlock;
import net.createhotsprings.registry.HSItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;

/** The Japanese materials: sliding doors and mats, tiled roofs and walls, the furniture of a room, and the washing place. */
public final class MaterialsPonderScenes {
    private MaterialsPonderScenes() { }

    private static CreateSceneBuilder open(SceneBuilder builder, String id, String title) {
        var scene = new CreateSceneBuilder(builder);
        scene.title(id, title);
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.85f);
        scene.showBasePlate();
        scene.idle(10);
        return scene;
    }

    private static void say(CreateSceneBuilder scene, String text, Vec3 at) {
        scene.overlay().showText(120).text(text).pointAt(at).placeNearTarget().attachKeyFrame();
        scene.idle(130);
    }

    public static void doors(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "sliding_doors", "Sliding doors and tatami");
        scene.world().showSection(util.select().fromTo(0, 1, 4, 8, 4, 4), Direction.DOWN);
        scene.idle(20);
        say(scene, "Set the leaf from the left half of the floor to make it slide left, or from the right half to make it slide right.",
            util.vector().centerOf(3, 2, 4));
        for (int x : new int[] {3, 4}) {
            scene.overlay().showControls(util.vector().centerOf(x, 2, 4), Pointing.DOWN, 20).rightClick();
            for (int y : new int[] {1, 2}) {
                scene.world().modifyBlock(new BlockPos(x, y, 4), state -> state.setValue(DoorBlock.OPEN, true), false);
            }
            scene.idle(20);
        }
        say(scene, "An open leaf slides into the wall or past the next leaf. Shut leaves line up; open ones pass in separate grooves. Redstone moves them too.",
            util.vector().centerOf(2, 2, 4));
        say(scene, "Fill the space above or beside the doors with shoji and lattice windows.", util.vector().centerOf(4, 3, 4));
        for (int z = 3; z >= 0; z--) {
            scene.world().showSection(util.select().fromTo(0, 1, z, 4, 1, z), Direction.DOWN);
            scene.idle(6);
        }
        say(scene, "Tatami halves complete a mat of one block by two on their own. Sneak while laying one to keep the direction you face.",
            util.vector().topOf(1, 1, 2));
        scene.world().showSection(util.select().fromTo(5, 1, 0, 8, 1, 3), Direction.DOWN);
        scene.idle(15);
        say(scene, "Ryukyu tatami has no border. Each half lies crosswise to the next and makes a chequered floor.", util.vector().topOf(6, 1, 2));
        scene.markAsFinished();
    }

    public static void roof(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "tiled_roof", "Tiled roofs and walls");
        scene.world().showSection(util.select().fromTo(1, 1, 2, 7, 3, 6), Direction.DOWN);
        scene.idle(20);
        say(scene, "Build the walls with white shikkui, charred yakisugi boards, and namako walls of tile and plaster.", util.vector().centerOf(3, 1, 2));
        for (int y = 4; y <= 6; y++) {
            scene.world().showSection(util.select().fromTo(0, y, 0, 8, y, 8), Direction.DOWN);
            scene.idle(12);
        }
        say(scene, "Build the slopes with roof tile stairs. Run a full row of roof tiles along the foot of each gable to cover the ceiling.",
            util.vector().centerOf(0, 4, 4));
        scene.world().showSection(util.select().fromTo(0, 7, 0, 8, 7, 8), Direction.DOWN);
        scene.idle(15);
        say(scene, "Run ridge tiles along the top and close both ends with an onigawara facing out.", util.vector().centerOf(0, 7, 4));
        say(scene, "Mix red or green dye into eight roof tiles to glaze them.", util.vector().centerOf(4, 5, 2));
        scene.markAsFinished();
    }

    public static void room(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "japanese_room", "A Japanese room");
        scene.world().showSection(util.select().fromTo(0, 1, 6, 8, 4, 8), Direction.DOWN);
        scene.idle(20);
        say(scene, "Hang a paper lantern under a block, on a wall, or stand it on the floor. An andon lamp lights a corner softly.",
            util.vector().centerOf(4, 3, 5));
        scene.world().showSection(util.select().fromTo(0, 1, 0, 8, 1, 5), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(3, 1, 3), Pointing.DOWN, 50).rightClick();
        say(scene, "Set zabuton cushions round a chabudai table and right-click one to sit. Sneak to get up.", util.vector().topOf(3, 1, 3));
        // A villager turns in, and the quilt rises over the body.
        var pillow = new BlockPos(6, 1, 4);
        scene.world().createEntity(level -> {
            var sleeper = new Villager(EntityType.VILLAGER, level);
            sleeper.setPos(6.5, 1.6875, 4.5);
            sleeper.setOldPosAndRot();
            sleeper.setPose(Pose.SLEEPING);
            sleeper.setSleepingPos(pillow);
            return sleeper;
        });
        for (var half : new BlockPos[] {pillow, pillow.north()}) {
            scene.world().modifyBlock(half, state -> state.setValue(BedBlock.OCCUPIED, true), false);
        }
        say(scene, "A two-block futon works as a bed, and a sleeper lies under its quilt. Inn residents stroll and bathe by day, then sleep on their own futons.",
            util.vector().topOf(6, 1, 4));
        say(scene, "A paper umbrella opens two blocks wide and stands two high. Leave the block above it free.", util.vector().topOf(1, 1, 1));
        scene.markAsFinished();
    }

    public static void yukata(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "yukata", "Yukata and geta");
        scene.world().showSection(util.select().fromTo(0, 1, 6, 8, 4, 8), Direction.DOWN);
        scene.idle(20);
        double x = 1.5;
        for (var yukata : HSItems.YUKATA.values()) {
            double at = x;
            scene.world().createEntity(level -> {
                var stand = BathPonderScenes.stand(level, at, 1, 4, EquipmentSlot.CHEST, new ItemStack(yukata.get()));
                stand.setItemSlot(EquipmentSlot.FEET, new ItemStack(HSItems.GETA.get()));
                return stand;
            });
            x += 2;
            scene.idle(8);
        }
        say(scene, "Seven carpets and a dye make a yukata: white with blue, blue with white, pink with red, or green with yellow.",
            new Vec3(3.5, 2.3, 4));
        scene.overlay().showControls(new Vec3(5.5, 3, 4), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.YUKATA.get("sakura_yukata").get()));
        say(scene, "Right-click to put it on, or place it in the chestplate slot. It covers you from the shoulders to the ankles.",
            new Vec3(5.5, 2.3, 4));
        scene.overlay().showControls(new Vec3(3.5, 1.4, 4), Pointing.UP, 60).rightClick().withItem(new ItemStack(HSItems.GETA.get()));
        say(scene, "Two strings above two wooden slabs make a pair of geta. They go in the boots slot.", new Vec3(3.5, 1.1, 4));
        say(scene, "Both are clothing for a stroll after the bath: they give no protection and no effects, and never wear out.",
            new Vec3(3.5, 2.3, 4));
        scene.markAsFinished();
    }

    public static void washing(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = open(builder, "washing_place", "The washing place and the rim of the bath");
        scene.world().showSection(util.select().fromTo(0, 1, 7, 8, 4, 8), Direction.DOWN);
        scene.idle(20);
        var faucet = new BlockPos(2, 2, 6);
        scene.world().showSection(util.select().fromTo(0, 1, 6, 8, 4, 6), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().centerOf(faucet), Pointing.DOWN, 40).rightClick();
        scene.world().modifyBlock(faucet, state -> state.setValue(FaucetBlock.OPEN, true), false);
        scene.overlay().showText(120)
            .text("Mount mirrors and faucets on the wall. Each press starts five seconds of water; press again to stop it early. Only a bath pail fills from it.")
            .pointAt(util.vector().centerOf(faucet)).placeNearTarget().attachKeyFrame();
        scene.idle(FaucetBlock.RUN_TICKS);
        scene.world().modifyBlock(faucet, state -> state.setValue(FaucetBlock.OPEN, false), false);
        scene.idle(130 - FaucetBlock.RUN_TICKS);
        var locker = new BlockPos(6, 1, 6);
        scene.overlay().showControls(util.vector().centerOf(locker), Pointing.DOWN, 40).rightClick();
        scene.world().modifyBlock(locker, state -> state.setValue(LockerBlock.OPEN, true), false);
        say(scene, "A changing room locker holds 27 stacks and a shoe locker 18. Anyone can open them.", util.vector().centerOf(locker));
        scene.world().modifyBlock(locker, state -> state.setValue(LockerBlock.OPEN, false), false);
        var sign = new BlockPos(6, 3, 6);
        scene.world().modifyBlock(sign, state -> state.setValue(OnsenSignBlock.LIT, false), false);
        scene.idle(12);
        scene.world().modifyBlock(sign, state -> state.setValue(OnsenSignBlock.LIT, true), false);
        say(scene, "Right-click the onsen sign to switch it. A redstone signal puts it out.", util.vector().centerOf(sign));
        scene.world().showSection(util.select().fromTo(0, 1, 0, 8, 2, 4), Direction.DOWN);
        scene.idle(15);
        say(scene, "Tiles, mikage granite, river stones, stone rims and boulders all hold bath water. Use them for the floor and the rim.",
            util.vector().topOf(4, 1, 0));
        scene.markAsFinished();
    }
}
