package net.createhotsprings.ponder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Hot ground by a river: finding it, digging, damming and setting the temperature (the kawayu storyboard). */
public final class KawayuPonderScenes {
    private static final BlockPos LEAD = new BlockPos(4, 1, 5);
    private static final BlockPos HOLE = new BlockPos(6, 2, 4);
    private static final BlockPos GAP = new BlockPos(2, 2, 4);
    private static final List<BlockPos> SEEPS = List.of(new BlockPos(3, 1, 3), LEAD, new BlockPos(5, 1, 4));
    /** Cloudy water with iron in it, whose rusty stains show well on grey stone. */
    private static final SpringData SPRING = new SpringData(Level.OVERWORLD, 2, 2, 338.15f, 6.8f, Map.of(Constituent.SODIUM, 420f,
        Constituent.FERROUS, 30f, Constituent.CALCIUM, 30f, Constituent.HYDROGEN_CARBONATE, 700f, Constituent.CHLORIDE, 380f, Constituent.METASILICIC_ACID, 160f));

    private KawayuPonderScenes() { }

    private static void bubbles(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos bed, int ticks) {
        var top = util.vector().topOf(bed);
        scene.effects().emitParticles(top.add(0, 0.1, 0), scene.effects().simpleParticleEmitter(ParticleTypes.BUBBLE, new Vec3(0, 0.05, 0)), 1, ticks);
        scene.effects().emitParticles(top.add(0, 1, 0), scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, 0.03, 0)), 0.4f, ticks);
    }

    public static void kawayu(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("kawayu", "River hot springs: a bath dug in the river");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.85f);
        scene.world().showSection(util.select().fromTo(0, 0, 0, 8, 1, 8), Direction.UP);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 2, 0, 8, 2, 8), Direction.DOWN);
        scene.idle(15);
        for (var seep : SEEPS) {
            bubbles(scene, util, seep, 520);
        }
        scene.effects().emitParticles(util.vector().topOf(HOLE), scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, 0.02, 0)), 0.3f, 150);
        scene.overlay().showControls(util.vector().topOf(HOLE), Pointing.DOWN, 120).rightClick().withItem(new ItemStack(HSItems.GEOTHERMAL_METER.get()));
        scene.overlay().showText(140)
            .text("By some rivers and lakes, and in some sea caves, the ground is hot: steam drifts over the bank and bubbles rise from the bed. A Geothermal Meter tells the way there, and where hot water will rise.")
            .pointAt(util.vector().topOf(HOLE)).placeNearTarget().attachKeyFrame();
        scene.idle(150);

        scene.overlay().showControls(util.vector().topOf(HOLE), Pointing.DOWN, 30).leftClick().withItem(new ItemStack(Items.IRON_SHOVEL));
        scene.idle(20);
        scene.world().destroyBlock(HOLE);
        scene.idle(5);
        scene.world().setBlock(HOLE.below(), HSBlocks.HOT_SPRING_GRAVEL.get().defaultBlockState(), true);
        scene.idle(8);
        scene.world().setBlock(HOLE, Blocks.WATER.defaultBlockState(), false);
        bubbles(scene, util, HOLE.below(), 300);
        scene.overlay().showText(130)
            .text("Dig where the steam rises, down to the level of the river. The bottom of the hole turns into Hot Spring Gravel, and hot water wells up.")
            .pointAt(util.vector().centerOf(HOLE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);

        var stones = new ArrayList<BlockPos>();
        for (int x = 3; x <= 5; x++) {
            stones.add(new BlockPos(x, 2, 2));
        }
        for (int z = 2; z <= 6; z++) {
            if (z != GAP.getZ()) {
                stones.add(new BlockPos(2, 2, z));
            }
        }
        for (int x = 3; x <= 5; x++) {
            stones.add(new BlockPos(x, 2, 6));
        }
        var kinds = new Block[] { Blocks.COBBLESTONE, Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE };
        for (int i = 0; i < stones.size(); i++) {
            scene.world().setBlock(stones.get(i), kinds[i % kinds.length].defaultBlockState(), true);
            scene.idle(3);
        }
        fill(scene, RiverSprings.springWater(SPRING, 6000));
        scene.overlay().showText(130)
            .text("In the open river the hot water is carried off. Pile stones, or any block that stops water, up to the surface around it and it becomes a bath.")
            .pointAt(util.vector().topOf(2, 2, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(140);

        for (var seep : SEEPS) {
            bubbles(scene, util, seep, 620);
        }
        bubbles(scene, util, HOLE.below(), 620);
        scene.effects().emitParticles(util.vector().topOf(GAP), scene.effects().simpleParticleEmitter(ParticleTypes.SPLASH, new Vec3(0.1, 0, 0)), 2, 150);
        scene.overlay().showText(150)
            .text("Each block of hot gravel gives 200 mB of hot water a second, and each gap one block wide lets in 400 mB of river water. The bath settles at the temperature where the two balance.")
            .pointAt(util.vector().topOf(GAP)).placeNearTarget().attachKeyFrame();
        scene.idle(160);

        scene.world().setBlock(GAP, HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST)
            .setValue(ChannelBlock.OPENING, 2), true);
        scene.overlay().showControls(util.vector().topOf(GAP), Pointing.DOWN, 80).rightClick();
        scene.overlay().showText(150)
            .text("Too hot: open another gap. Too cool: close one, or dig for more hot water. A Sluice Gate in the gap, facing into the bath, sets the river water in four steps.")
            .pointAt(util.vector().topOf(GAP)).placeNearTarget().attachKeyFrame();
        scene.idle(160);
        scene.overlay().showText(130)
            .text("A gap two blocks wide joins the bath to the river, and the hot water is lost. Goggles on the gravel show the temperature and both flows. A thermometer, a spring analyzer, a glass bottle or a bucket works right on the water.")
            .pointAt(util.vector().topOf(4, 2, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(140);

        scene.overlay().showText(140)
            .text("As the bath is used, minerals in the water slowly stain the stones round it, as they do a built bath. An old ring of stones found in a river is heavily stained already.")
            .pointAt(util.vector().topOf(4, 2, 6)).placeNearTarget().attachKeyFrame();
        for (int ticks : new int[] { 2400, 9600, 24000 }) {
            scene.idle(25);
            scene.world().modifyBlockEntity(LEAD, BathSpoutBlockEntity.class, pool -> pool.deposit().expose(SPRING, ticks));
        }
        scene.idle(75);
        scene.markAsFinished();
    }

    private static void fill(CreateSceneBuilder scene, net.neoforged.neoforge.fluids.FluidStack water) {
        scene.world().modifyBlockEntity(LEAD, BathSpoutBlockEntity.class, pool -> {
            var columns = new ArrayList<BlockPos>();
            for (int x = 3; x <= 5; x++) {
                for (int z = 3; z <= 5; z++) {
                    columns.add(new BlockPos(x, 2, z));
                }
            }
            columns.add(HOLE);
            pool.showRiver(new BathShape(BathShape.Problem.WHOLE, LEAD, columns, 1, List.of()), 4, 4);
            pool.pour(water, IFluidHandler.FluidAction.EXECUTE);
        });
    }
}
