package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.BathFilterBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.yubatake.YubatakeBlock;
import net.createhotsprings.yubatake.YubatakeBlockEntity;
import net.createkombinat.api.fluid.FluidStates;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * The additions of 0.5.0: the circulation filter, bath covers and the notice board, foot baths, eggs and animals (the bath_extras storyboard:
 * the 3×3 bath with a filter loop beside it), and the yubatake (five troughs in a row).
 */
public final class ExtrasPonderScenes {
    private static final BlockPos SPOUT = new BlockPos(3, 2, 3);
    private static final BlockPos DRAIN = new BlockPos(5, 1, 3);
    private static final BlockPos FILTER = new BlockPos(1, 1, 3);
    private static final BlockPos CENTRE = new BlockPos(5, 2, 3);
    private static final BlockPos BOARD = new BlockPos(5, 2, 6);
    /** A sodium chloride spring at 42 °C, as in the bath scenes. */
    private static final SpringData SPRING = new SpringData(Level.OVERWORLD, 0, 0, 315.15f, 7.4f,
        Map.of(Constituent.SODIUM, 2400f, Constituent.CHLORIDE, 3600f));
    /** A simple sulfur spring at 95 °C, hydrogen sulfide type: what a real yubatake cools. */
    private static final SpringData SULFUR = new SpringData(Level.OVERWORLD, 1, 0, 368.15f, 6.8f, Map.of(Constituent.SODIUM, 60f,
        Constituent.CALCIUM, 20f, Constituent.HYDROGEN_CARBONATE, 120f, Constituent.CHLORIDE, 40f, Constituent.HYDROGEN_SULFIDE, 30f,
        Constituent.HYDROSULFIDE, 5f));

    private ExtrasPonderScenes() {
    }

    private static FluidStack water(SpringData spring, int amount, double kelvin) {
        var stack = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
        stack.set(HSComponents.SPRING.get(), spring);
        return FluidStates.with(stack, kelvin, FluidStates.pascal(stack));
    }

    private static void pour(CreateSceneBuilder scene, int amount, double kelvin) {
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> {
            spout.refreshShape();
            spout.pour(water(SPRING, amount, kelvin), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    private static void empty(CreateSceneBuilder scene) {
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.water().remove(spout.water().amount()));
    }

    private static void showBath(CreateSceneBuilder scene, SceneBuildingUtil util) {
        scene.configureBasePlate(0, 0, 8);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(3, 1, 1, 7, 2, 5), Direction.DOWN);
        scene.idle(10);
    }

    public static void filter(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath_filter", "Filtering the bath water");
        showBath(scene, util);
        pour(scene, 9000, 314.15);
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.soil(25, 5));
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 2, 2, 2, 4), Direction.EAST);
        scene.idle(10);
        scene.world().setKineticSpeed(util.select().position(3, 0, 3).add(util.select().position(3, 0, 2)), 64);
        scene.world().setKineticSpeed(util.select().position(2, 2, 3).add(util.select().position(2, 2, 2)), 64);
        scene.overlay().showText(120)
            .text("A Bath Filter takes water drained from a bath at its back and holds it filtered at its front, for a pump to send back to the spout.")
            .pointAt(util.vector().topOf(FILTER)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(120)
            .text("Clean sand takes out 60% of the dirt in the water passing through. The dirt stays in the sand: the fuller it is, the less it takes out.")
            .pointAt(util.vector().topOf(FILTER)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.soil(10, 5));
        scene.overlay().showText(140)
            .text("Sand does not take out bacteria, and from half clogged the dirt in it breeds them. Filter together with chlorine or water returned at 60 °C.")
            .pointAt(util.vector().topOf(FILTER)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showControls(util.vector().topOf(FILTER), Pointing.DOWN, 60).rightClick().whileSneaking();
        scene.idle(10);
        scene.world().modifyBlockEntity(FILTER, BathFilterBlockEntity.class, BathFilterBlockEntity::backwash);
        scene.overlay().showText(110)
            .text("Sneak and use an empty hand on the filter to backwash the sand clean. Goggles show how clogged it is.")
            .pointAt(util.vector().topOf(FILTER)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110)
            .text("Filtered water came out of a bath, so the spout posts it as circulated. Filtering does not bring back what the water lost with time.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void cover(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath_cover", "Covering the bath");
        showBath(scene, util);
        pour(scene, 9000, 314.15);
        scene.idle(10);
        for (int x = 4; x <= 6; x++) {
            for (int z = 2; z <= 3; z++) {
                scene.world().setBlock(new BlockPos(x, 3, z), HSBlocks.BATH_COVER.get().defaultBlockState(), false);
                scene.world().showSection(util.select().position(x, 3, z), Direction.DOWN);
                scene.idle(4);
            }
        }
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, BathSpoutBlockEntity::refreshShape);
        scene.overlay().showText(120)
            .text("Lay Bath Covers in the blocks just above the water, resting at the top of the rim. The spout counts the columns covered.")
            .pointAt(util.vector().topOf(new BlockPos(5, 3, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(130)
            .text("A covered column loses heat at 0.15 of the open rate, takes no dirt from the sky and keeps its hydrogen sulfide, carbon dioxide and radon longer.")
            .pointAt(util.vector().topOf(new BlockPos(5, 3, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(110)
            .text("Cover the bath while nobody is in it, and take the covers off to soak.")
            .pointAt(util.vector().topOf(new BlockPos(5, 2, 4))).placeNearTarget();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void noticeBoard(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("notice_board", "Posting the analysis");
        showBath(scene, util);
        pour(scene, 9000, 314.15);
        scene.idle(10);
        scene.world().setBlock(BOARD, HSBlocks.NOTICE_BOARD.get().defaultBlockState().setValue(NoticeBoardBlock.FACING, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(BOARD), Direction.NORTH);
        scene.idle(10);
        scene.overlay().showText(100)
            .text("Hang a Notice Board on a wall near the bath.")
            .pointAt(util.vector().blockSurface(BOARD, Direction.SOUTH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().blockSurface(BOARD, Direction.SOUTH), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.ANALYSIS_SHEET.get()));
        scene.idle(10);
        scene.world().modifyBlockEntity(BOARD, NoticeBoardBlockEntity.class, board -> {
            board.post(SPRING);
            board.look();
        });
        scene.overlay().showText(140)
            .text("Use an analysis sheet on it to post it. The board shows the spring and, from the nearest bath within 8 blocks, its notices, temperature and state.")
            .pointAt(util.vector().blockSurface(BOARD, Direction.SOUTH)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showText(120)
            .text("If the sheet is the analysis of the bath's main spring, the bath counts as analysed, as when the sheet is used on the spout.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget();
        scene.idle(130);
        scene.overlay().showText(90)
            .text("Sneak and use an empty hand to take the sheet down.")
            .pointAt(util.vector().blockSurface(BOARD, Direction.SOUTH)).placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    public static void pleasures(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath_pleasures", "Foot baths, eggs and animals");
        showBath(scene, util);
        pour(scene, 9000, 314.15);
        scene.idle(10);
        scene.overlay().showControls(util.vector().blockSurface(SPOUT, Direction.UP), Pointing.DOWN, 60).rightClick().whileSneaking();
        scene.idle(10);
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.setFootBath(true));
        scene.overlay().showText(130)
            .text("Sneak and use an empty hand on the spout of a one-deep bath to make it a foot bath: it holds water 0.4 blocks deep and lets the rest overflow.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(130)
            .text("Feet in the water give half the Afterglow of a full soak, with no regeneration and no other effects of the spring, but never overheat.")
            .pointAt(util.vector().topOf(CENTRE.below())).placeNearTarget();
        scene.idle(140);
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.setFootBath(false));
        pour(scene, 6000, 314.15);
        scene.idle(10);

        var cow = scene.world().createEntity(level -> {
            var animal = EntityType.COW.create(level);
            animal.setPos(5.5, 2, 3.5);
            animal.setYRot(180);
            return animal;
        });
        scene.idle(10);
        scene.overlay().showText(120)
            .text("Animals and villagers soak too: therapeutic water regenerates them, rotten water poisons them and water too hot scalds them.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().modifyEntity(cow, entity -> entity.discard());
        scene.idle(10);

        empty(scene);
        pour(scene, 9000, 341.15);
        scene.idle(10);
        var egg = scene.world().createItemEntity(new Vec3(5.5, 3, 3.5), Vec3.ZERO, new ItemStack(Items.EGG));
        scene.idle(20);
        scene.overlay().showText(130)
            .text("Drop eggs into water of 65 °C or more. A minute below 70 °C makes onsen eggs; a minute at 70 °C or more boils them hard.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(70);
        scene.world().modifyEntity(egg, entity -> ((ItemEntity) entity).setItem(new ItemStack(HSItems.ONSEN_EGG.get())));
        scene.idle(70);
        scene.overlay().showText(110)
            .text("Water that cooks eggs is far too hot to soak in: keep a bath for the eggs apart.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void yubatake(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("yubatake", "Cooling spring water in a yubatake");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 2, 6, 1, 2), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Yubatake troughs are open wooden channels. Each passes its water on to the block it faces: lay them in a row.")
            .pointAt(util.vector().topOf(new BlockPos(1, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        FluidStack[] flowing = {water(SULFUR, 500, 368.15)};
        for (int x = 1; x <= 5; x++) {
            var pos = new BlockPos(x, 1, 2);
            scene.world().modifyBlockEntity(pos, YubatakeBlockEntity.class, trough -> {
                trough.inlet().fill(flowing[0], IFluidHandler.FluidAction.EXECUTE);
                flowing[0] = trough.held();
            });
            scene.idle(8);
        }
        scene.overlay().showText(130)
            .text("Each trough cools the water by a tenth of its difference from the air. Ten troughs bring 95 °C water down to about 43 °C on a 15 °C day.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(120)
            .text("No water is added and nothing is heated: cooled this way, spring water still counts as spring water at the bath.")
            .pointAt(util.vector().topOf(new BlockPos(5, 1, 2))).placeNearTarget();
        scene.idle(130);

        for (int stage = 1; stage <= 3; stage++) {
            int deposit = stage;
            scene.world().modifyBlocks(util.select().fromTo(1, 1, 2, 5, 1, 2), state -> state.setValue(YubatakeBlock.DEPOSIT, deposit), false);
            scene.idle(15);
        }
        scene.overlay().showText(130)
            .text("Sulfur water leaves yunohana, the flowers of sulfur, on the boards. Use an empty hand on a trough to gather them.")
            .pointAt(util.vector().topOf(new BlockPos(2, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.overlay().showControls(util.vector().topOf(new BlockPos(2, 1, 2)), Pointing.DOWN, 50).rightClick()
            .withItem(new ItemStack(HSItems.YUNOHANA.get()));
        scene.world().modifyBlock(new BlockPos(2, 1, 2), state -> state.setValue(YubatakeBlock.DEPOSIT, 0), false);
        scene.idle(60);
        scene.overlay().showText(130)
            .text("Use yunohana on a bath spout to dissolve them in the water as a bath additive: 20 mg of sulfur each. The spout posts a bath additive.")
            .pointAt(util.vector().topOf(new BlockPos(6, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }
}
