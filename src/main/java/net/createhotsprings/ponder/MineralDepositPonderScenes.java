package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleEntity;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** Mineral deposits as seen after prolonged exposure to three example spring waters. */
public final class MineralDepositPonderScenes {
    private static final BlockPos SPOUT = new BlockPos(1, 2, 3);
    private static final BlockPos OUTLET = new BlockPos(3, 3, 1);
    private static final int IRON = 0xBE6034;
    private static final int SULFUR = 0xF1CD55;
    private static final int CARBONATE = 0xF8F2DD;

    private MineralDepositPonderScenes() {
    }

    private static void deposit(CreateSceneBuilder scene, int stage, int color) {
        var tag = new CompoundTag();
        if (stage > 0) {
            var mineral = new CompoundTag();
            mineral.putInt("Stage", stage);
            mineral.putInt("Color", color);
            // Cloudy water, whose marks are easy to see.
            mineral.putFloat("Strength", 1);
            tag.put("MineralDeposit", mineral);
        }
        // Load only the visual deposit so the preview water, bath shape and flow stay intact.
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.deposit().load(tag));
        scene.world().modifyBlockEntity(OUTLET, NozzleEntity.class, outlet -> outlet.deposit().load(tag));
        for (int z = 1; z <= 5; z++) {
            scene.world().modifyBlockEntity(new BlockPos(6, 2, z), ChannelEntity.class, flume -> flume.deposit().load(tag));
        }
    }

    private static void grow(CreateSceneBuilder scene, int color) {
        for (int stage = 1; stage <= 3; stage++) {
            deposit(scene, stage, color);
            scene.idle(30);
        }
    }

    public static void minerals(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("mineral_deposits", "Mineral deposits from spring water");
        scene.configureBasePlate(0, 0, 8);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 7, 3, 7), Direction.DOWN);
        scene.idle(10);
        BathPonderScenes.pour(scene, SPOUT, 9000);
        scene.world().modifyBlockEntity(OUTLET, NozzleEntity.class, outlet -> outlet.preview(315, 12, 2.9f));
        for (int z = 1; z <= 5; z++) {
            scene.world().modifyBlockEntity(new BlockPos(6, 2, z), ChannelEntity.class, flume -> flume.preview(315, 12, -1, -1, -1));
        }
        scene.overlay().showText(100)
            .text("With prolonged exposure to mineral-rich spring water, deposits gradually appear on spouts, bath rims and flumes.")
            .pointAt(util.vector().topOf(SPOUT)).placeNearTarget().attachKeyFrame();
        scene.idle(110);

        scene.overlay().showText(140)
            .text("Iron-rich spring water leaves rusty reddish-brown deposits. The coating builds up in three stages.")
            .pointAt(util.vector().topOf(SPOUT)).placeNearTarget().attachKeyFrame();
        grow(scene, IRON);
        scene.idle(60);

        deposit(scene, 0, 0);
        scene.overlay().showText(140)
            .text("In a separate example, sulfur-rich spring water leaves yellow deposits on the surfaces it wets.")
            .pointAt(util.vector().topOf(new BlockPos(6, 2, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(15);
        grow(scene, SULFUR);
        scene.idle(45);

        deposit(scene, 0, 0);
        scene.overlay().showText(140)
            .text("Water rich in calcium and bicarbonate leaves pale white carbonate deposits.")
            .pointAt(util.vector().topOf(OUTLET)).placeNearTarget().attachKeyFrame();
        scene.idle(15);
        grow(scene, CARBONATE);
        scene.idle(45);

        scene.overlay().showText(110)
            .text("These coatings are purely visual. Water flow, bath properties and collectible yunohana are unaffected.")
            .pointAt(util.vector().topOf(new BlockPos(3, 2, 5))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }
}
