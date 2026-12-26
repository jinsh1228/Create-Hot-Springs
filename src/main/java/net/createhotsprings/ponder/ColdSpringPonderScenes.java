package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** A cold mineral spring in a mountainside, the mineral water bottled there, and the cider made of it (the cold_spring storyboard). */
public final class ColdSpringPonderScenes {
    private static final BlockPos VENT = new BlockPos(3, 3, 4);
    /** The falling water in front of the face. */
    private static final Vec3 FALL = new Vec3(3.5, 2.2, 3.6);

    private ColdSpringPonderScenes() {
    }

    private static void show(CreateSceneBuilder scene, SceneBuildingUtil util) {
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.95f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().layersFrom(1), Direction.DOWN);
        scene.idle(15);
        scene.world().modifyBlockEntity(VENT, NozzleEntity.class, spring -> spring.preview(281, 40, 1));
    }

    public static void spring(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("cold_spring", "Cold mineral springs on mountainsides");
        show(scene, util);
        scene.idle(10);
        scene.overlay().showText(130)
            .text("Rarely, a cold mineral spring of 10 °C or less runs out of a rock face on a mountainside. Look on mountains without snow, and listen for the falling water.")
            .pointAt(util.vector().blockSurface(VENT, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(110)
            .text("It makes no pool: the water only falls and runs off. It pours into a bath or a flume set under it.")
            .pointAt(util.vector().topOf(new BlockPos(3, 0, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showControls(FALL, Pointing.RIGHT, 70).rightClick().withItem(new ItemStack(Items.GLASS_BOTTLE));
        scene.overlay().showText(110)
            .text("Use a glass bottle on the spring or its falling water to get Mineral Water, or a bucket to carry the water to a bath. The spring never runs dry.")
            .pointAt(FALL).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showControls(util.vector().topOf(new BlockPos(3, 1, 1)), Pointing.DOWN, 100).withItem(new ItemStack(HSItems.MINERAL_WATER.get()));
        scene.overlay().showText(120)
            .text("Drinking it leaves you Refreshed for two minutes: fire on you burns out sooner. With Cold Sweat it also keeps the heat off.")
            .independent(20).attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(90)
            .text("The spring cannot be crafted, and gives nothing back when broken.")
            .pointAt(util.vector().blockSurface(VENT, Direction.NORTH)).placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    public static void cider(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("yotsuya_cider", "Yotsuya Cider after a bath");
        show(scene, util);
        var hand = util.vector().topOf(new BlockPos(3, 1, 1));
        scene.overlay().showControls(hand, Pointing.DOWN, 45).withItem(new ItemStack(HSItems.MINERAL_WATER.get()));
        scene.idle(50);
        scene.overlay().showControls(hand, Pointing.DOWN, 50).withItem(new ItemStack(Items.SUGAR));
        scene.overlay().showText(110)
            .text("Craft Mineral Water with sugar to make Yotsuya Cider. Bath attendants sell it for one emerald, too.")
            .independent(20).attachKeyFrame();
        scene.idle(60);
        scene.overlay().showControls(hand, Pointing.DOWN, 170).rightClick().withItem(new ItemStack(HSItems.YOTSUYA_CIDER.get()));
        scene.idle(60);
        scene.overlay().showText(130)
            .text("Finish drinking it during Afterglow to be Invigorated for five minutes: you walk 15%% and dig 10%% faster, and nausea, slowness, weakness and mining fatigue are kept off.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(110)
            .text("Any bottle leaves you Refreshed for five minutes: fire on you burns out sooner. With Cold Sweat it also keeps the heat off.")
            .independent(20).attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }
}
