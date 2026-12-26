package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.BathFilterBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.food.FoodSteamerBlockEntity;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.spring.WaterTemperature;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.ParticleEmitter;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createhotsprings.town.NorenBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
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
 * the 3×3 bath with a filter loop beside it), and the yunohana of the flumes (six flumes in a row).
 */
public final class ExtrasPonderScenes {
    private static final BlockPos SPOUT = new BlockPos(3, 2, 3);
    private static final BlockPos DRAIN = new BlockPos(5, 1, 3);
    private static final BlockPos FILTER = new BlockPos(1, 1, 3);
    private static final BlockPos CENTRE = new BlockPos(5, 2, 3);
    /** On the outer face of the north rim, which the camera looks at. */
    private static final BlockPos BOARD = new BlockPos(5, 2, 0);
    /** A sodium chloride spring at 42 °C, as in the bath scenes. */
    private static final SpringData SPRING = new SpringData(Level.OVERWORLD, 0, 0, 315.15f, 7.4f,
        Map.of(Constituent.SODIUM, 2400f, Constituent.CHLORIDE, 3600f));
    /** A simple sulfur spring at 95 °C, hydrogen sulfide type: what a real hot spring field cools. */
    private static final SpringData SULFUR = new SpringData(Level.OVERWORLD, 1, 0, 368.15f, 6.8f, Map.of(Constituent.SODIUM, 60f,
        Constituent.CALCIUM, 20f, Constituent.HYDROGEN_CARBONATE, 120f, Constituent.CHLORIDE, 40f, Constituent.HYDROGEN_SULFIDE, 30f,
        Constituent.HYDROSULFIDE, 5f));

    private ExtrasPonderScenes() {
    }

    private static FluidStack water(SpringData spring, int amount, double kelvin) {
        var stack = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
        stack.set(HSComponents.SPRING.get(), spring);
        return WaterTemperature.with(stack, kelvin);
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

    public static void mudBath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("mud_bath", "Mud baths and showers");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(20);
        scene.overlay().showText(95)
            .text("Line the entire bath floor with mud. Soaking grants Beauty at any temperature.")
            .pointAt(util.vector().topOf(new BlockPos(2, 0, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(40);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 4, 6), Direction.DOWN);
        scene.idle(20);
        scene.world().modifyBlockEntity(new BlockPos(0, 1, 3), BathSpoutBlockEntity.class, bath -> {
            bath.refreshShape();
            bath.pour(water(SPRING, 9000, 312.15), IFluidHandler.FluidAction.EXECUTE);
        });
        scene.idle(45);
        var head = new Vec3(5.5, 3.5, 3.5);
        // One particle draws the whole shower for as long as it is asked to; it falls two blocks to the floor of the scene.
        scene.effects().emitParticles(new Vec3(5.5, 3, 3.5), scene.effects().simpleParticleEmitter(
                net.createhotsprings.flow.ChannelEffects.SHOWER_STREAM.get(), new Vec3(100, 2 + 9.5 / 16, 1)), 1, 1);
        scene.overlay().showText(100)
            .text("Right-click a shower and stand under it to wash off mud, or the sweat of a sauna. It needs no water supply, and Beauty stays.")
            .pointAt(head).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    public static void vibra(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("vibra", "Bubble jets");
        scene.configureBasePlate(0, 0, 8);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 0, 7, 2, 6), Direction.DOWN);
        scene.idle(10);
        var plate = new BlockPos(4, 1, 3);
        var outlet = util.vector().topOf(plate);
        scene.overlay().showText(90)
            .text("Set the bubble jet into the bath floor with its holes facing up.")
            .pointAt(outlet).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        // Ponder replays the water and bubble columns locally without a server bath controller.
        for (int x = 2; x <= 6; x++) {
            for (int z = 1; z <= 5; z++) {
                scene.world().setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), false);
            }
        }
        ParticleEmitter stream = (level, x, y, z) -> {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(level.getRandom().nextDouble()) * 2.5;
            if (radius > 1.5 && level.getRandom().nextDouble() < radius - 1.5) return;
            double dx = Math.cos(angle) * radius, dz = Math.sin(angle) * radius;
            level.addParticle(ParticleTypes.BUBBLE_COLUMN_UP, x + dx, y, z + dz, -dz * .01, .07, dx * .01);
            if (level.getRandom().nextInt(5) == 0) {
                level.addParticle(ParticleTypes.BUBBLE_POP, x + dx, y + .83, z + dz, 0, .015, 0);
            }
        };
        var surface = outlet.add(0, 8.0 / 9.0, 0);
        scene.effects().emitParticles(outlet.add(0, .07, 0), stream, 52, 105);
        scene.overlay().showText(100)
            .text("One active jet sends dense, tiny bubbles swirling in a circle up to 2.5 blocks from its center, churning the surface into milky white foam.")
            .pointAt(surface).placeNearTarget().attachKeyFrame();
        scene.idle(115);
        scene.overlay().showControls(outlet, Pointing.DOWN, 60).rightClick();
        scene.world().modifyBlock(plate, state -> state.cycle(net.createhotsprings.bath.VibraBlock.ENABLED), false);
        scene.overlay().showText(100)
            .text("Right-click the jet with an empty hand to switch it off or on.")
            .pointAt(outlet).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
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
            .text("Clean sand takes out 60%% of the dirt in the water passing through. The dirt stays in the sand: the fuller it is, the less it takes out.")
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
        // Reuse the two pumps to demonstrate a heating loop instead of the sand filter.
        scene.world().setBlock(FILTER.below(), AllBlocks.BLAZE_BURNER.getDefaultState()
            .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED), false);
        scene.world().setBlock(FILTER, AllBlocks.FLUID_TANK.getDefaultState(), false);
        scene.idle(15);
        scene.overlay().showText(150)
            .text("For reheating, pump drained water into a Create Fluid Tank over a lit Blaze Burner. Pump the hot water back to the spout.")
            .pointAt(util.vector().topOf(FILTER)).placeNearTarget().attachKeyFrame();
        scene.idle(160);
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
        scene.world().setBlock(BOARD, HSBlocks.NOTICE_BOARD.get().defaultBlockState().setValue(NoticeBoardBlock.FACING, Direction.NORTH), false);
        scene.world().showSection(util.select().position(BOARD), Direction.SOUTH);
        scene.idle(10);
        scene.overlay().showText(100)
            .text("Hang a Notice Board on a wall near the bath.")
            .pointAt(util.vector().blockSurface(BOARD, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().blockSurface(BOARD, Direction.NORTH), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.ANALYSIS_SHEET.get()));
        scene.idle(10);
        scene.world().modifyBlockEntity(BOARD, NoticeBoardBlockEntity.class, board -> {
            board.post(SPRING);
            board.look();
        });
        scene.overlay().showText(140)
            .text("Use an analysis sheet from the Spring Analyzer on it to post it. The board shows the spring and, from the nearest bath within 8 blocks, its notices, temperature and state.")
            .pointAt(util.vector().blockSurface(BOARD, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showText(120)
            .text("If the sheet is the analysis of the bath's main spring, the bath counts as analysed, as when the sheet is used on the spout.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget();
        scene.idle(130);
        scene.overlay().showText(90)
            .text("Sneak and use an empty hand to take the sheet down.")
            .pointAt(util.vector().blockSurface(BOARD, Direction.NORTH)).placeNearTarget();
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
            .text("Animals and villagers regenerate only in therapeutic water from 38 °C to below 42 °C. Rotten water poisons them and very hot water scalds them.")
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

    /** A row of six flumes with sulfur water running through: it cools on the way and leaves yunohana on the boards. */
    public static void yunohana(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("yunohana", "Yunohana in the flumes");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 2, 5, 1, 2), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Spring water runs along flumes without any power. Lay them in a row and it flows from one to the next.")
            .pointAt(util.vector().topOf(new BlockPos(1, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        for (int x = 0; x <= 5; x++) {
            double kelvin = 368.15 - x * 4.5;
            scene.world().modifyBlockEntity(new BlockPos(x, 1, 2), ChannelEntity.class, flume -> flume.preview(kelvin, 12, -1, -1, -1));
            scene.idle(8);
        }
        scene.overlay().showText(130)
            .text("It gives its heat to the air on the way: the longer the run and the slower the stream, the cooler it gets.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(120)
            .text("No water is added and nothing is heated: cooled this way, spring water still counts as spring water at the bath.")
            .pointAt(util.vector().topOf(new BlockPos(5, 1, 2))).placeNearTarget();
        scene.idle(130);

        for (int stage = 1; stage <= 3; stage++) {
            double mg = stage == 1 ? 50 : stage == 2 ? 350 : 800;
            for (int x = 0; x <= 5; x++) {
                scene.world().modifyBlockEntity(new BlockPos(x, 1, 2), ChannelEntity.class, flume -> flume.previewDeposit(mg));
            }
            scene.idle(15);
        }
        scene.overlay().showText(130)
            .text("Spring water leaves yunohana on the boards of each flume it runs through. The spring type decides the kind: sulfur for a sulfur spring. Gather them with a Yunohana Rake.")
            .pointAt(util.vector().topOf(new BlockPos(2, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.overlay().showControls(util.vector().topOf(new BlockPos(2, 1, 2)), Pointing.DOWN, 50).rightClick()
            .withItem(new ItemStack(HSItems.YUNOHANA_RAKE.get()));
        scene.world().modifyBlockEntity(new BlockPos(2, 1, 2), ChannelEntity.class, flume -> flume.previewDeposit(0));
        scene.idle(60);
        for (int x = 0; x <= 5; x++) {
            scene.world().modifyBlockEntity(new BlockPos(x, 1, 2), ChannelEntity.class, flume -> {
                flume.previewDeposit(0);
                flume.previewDeposit(CloudyMineral.IRON, 480);
                flume.previewDeposit(CloudyMineral.ALUM, 320);
            });
        }
        scene.overlay().showText(140)
            .text("A spring of several types leaves every kind that suits it, more of the stronger one. It coats the floor and the walls, and the water always runs on.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showText(130)
            .text("Use yunohana on a bath spout to dissolve them in the water as a bath additive: 20 mg of sulfur each. The spout posts a bath additive.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    /** A yunohana block beside water grows a cluster of yunohana in four stages, as amethyst does. */
    public static void yunohanaCluster(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("yunohana_cluster", "Yunohana blocks and clusters");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 3, 4), Direction.DOWN);
        scene.idle(10);
        var block = new BlockPos(3, 1, 2);
        scene.overlay().showText(110)
            .text("Hot springs leave a crust round their pools: yunohana blocks, with clusters of yunohana growing out of them. A sulfur spring leaves sulfur yunohana.")
            .pointAt(util.vector().topOf(block)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110)
            .text("With water or hot spring water within four blocks, a yunohana block grows clusters on its faces. It is slow: hours in all.")
            .pointAt(util.vector().centerOf(4, 1, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        var up = new BlockPos(3, 2, 2);
        for (int age = 1; age <= 3; age++) {
            int stage = age;
            scene.idle(30);
            scene.world().modifyBlock(up, state -> state.setValue(net.createhotsprings.block.YunohanaClusterBlock.AGE, stage), false);
        }
        scene.idle(70);
        scene.world().setBlock(new BlockPos(2, 1, 2), HSBlocks.YUNOHANA_CLUSTER.get().defaultBlockState()
            .setValue(net.createhotsprings.block.YunohanaClusterBlock.AGE, 3)
            .setValue(net.createhotsprings.block.YunohanaClusterBlock.FACING, Direction.WEST), false);
        scene.world().setBlock(new BlockPos(3, 1, 1), HSBlocks.YUNOHANA_CLUSTER.get().defaultBlockState()
            .setValue(net.createhotsprings.block.YunohanaClusterBlock.AGE, 2)
            .setValue(net.createhotsprings.block.YunohanaClusterBlock.FACING, Direction.NORTH), false);
        scene.idle(20);
        scene.overlay().showText(120)
            .text("The bud, two middle stages and the full cluster are four stages. Mine a full cluster with a pickaxe for 2 to 4 yunohana (Fortune adds more); Silk Touch takes the cluster itself.")
            .pointAt(util.vector().topOf(up)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(util.vector().topOf(up), Pointing.DOWN, 40).rightClick()
            .withItem(new ItemStack(Items.IRON_PICKAXE));
        scene.idle(50);
        int place = 0;
        for (var mineral : new CloudyMineral[] {CloudyMineral.IRON, CloudyMineral.LIME, CloudyMineral.ALUM, CloudyMineral.SILICA}) {
            var crust = new BlockPos(place++, 1, 0);
            scene.world().setBlock(crust, HSBlocks.YUNOHANA_BLOCKS.get(mineral).get().defaultBlockState(), false);
            scene.world().setBlock(crust.above(), HSBlocks.YUNOHANA_CLUSTERS.get(mineral).get().defaultBlockState(), false);
        }
        scene.idle(10);
        scene.overlay().showText(140)
            .text("Other springs leave iron, lime, alum or silica yunohana. Where a spring is of several types, each kind lies in patches of its own.")
            .pointAt(util.vector().topOf(new BlockPos(1, 1, 0))).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.markAsFinished();
    }

    public static void furnishings(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("furnishings", "A Japanese bathhouse");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 8, 5, 8), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(125)
            .text("Place a bathhouse counter so an unemployed villager can become a bath attendant and sell bottled milk.")
            .pointAt(util.vector().topOf(new BlockPos(2, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(135);
        scene.overlay().showText(130)
            .text("Walk through the noren, put clothes in the basket, then right-click a stool to sit. Sneak to get up.")
            .pointAt(util.vector().topOf(new BlockPos(5, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(130)
            .text("Right-click the clock to read it. Beside water, the deer scarer pours out water, then taps the stone as it swings back.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(130)
            .text("The bathhouses of the towns have a sauna, a plunge pool and open-air baths behind the bath halls. The largest also has warm stones to lie on, wide changing rooms and halls to rest in.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(130)
            .text("At work, a yumori clears deposits from nearby flumes and stores the yunohana in the collection basket. Leave room in it.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    public static void noren(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("noren", "Hanging noren in a row");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 5, 8, 5, 5), Direction.DOWN);
        scene.idle(15);
        var right = new BlockPos(3, 3, 4);
        var middle = right.east();
        var left = middle.east();
        scene.world().showSection(util.select().position(middle), Direction.SOUTH);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Noren come in blue with the mark for men, in red with the mark for women, and in both colors with the hot spring mark or the character yu.")
            .pointAt(util.vector().blockSurface(middle, Direction.NORTH)).attachKeyFrame();
        scene.idle(120);
        scene.world().modifyBlock(middle, state -> state.setValue(NorenBlock.PART, NorenBlock.Part.RIGHT), false);
        scene.world().modifyBlock(left, state -> state.setValue(NorenBlock.PART, NorenBlock.Part.LEFT), false);
        scene.world().showSection(util.select().position(left), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showText(110)
            .text("Hang the same noren side by side and they share one mark in the middle. Over a gap, each side shows half of it.")
            .pointAt(util.vector().blockSurface(left, Direction.NORTH)).attachKeyFrame();
        scene.idle(120);
        scene.world().modifyBlock(middle, state -> state.setValue(NorenBlock.PART, NorenBlock.Part.WHOLE), false);
        scene.world().modifyBlock(left, state -> state.setValue(NorenBlock.PART, NorenBlock.Part.NONE), false);
        scene.world().showSection(util.select().position(right), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("With an odd number, the mark is on the middle one.")
            .pointAt(util.vector().blockSurface(middle, Direction.NORTH)).attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().fromTo(1, 2, 4, 2, 3, 4), Direction.SOUTH);
        scene.world().showSection(util.select().fromTo(6, 2, 4, 7, 3, 4), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showText(110)
            .text("Long noren are two blocks high. A different kind or length beside it starts a row of its own.")
            .pointAt(util.vector().blockSurface(new BlockPos(1, 2, 4), Direction.NORTH)).attachKeyFrame();
        scene.idle(120);
        var walked = util.select().fromTo(6, 2, 4, 6, 3, 4);
        scene.world().modifyBlocks(walked, state -> state.setValue(NorenBlock.SWING, NorenBlock.Swing.BACK), false);
        scene.overlay().showText(90)
            .text("Walk through, and the cloth swings away from you and falls back.")
            .pointAt(util.vector().blockSurface(new BlockPos(6, 2, 4), Direction.NORTH)).attachKeyFrame();
        scene.idle(40);
        scene.world().modifyBlocks(walked, state -> state.setValue(NorenBlock.SWING, NorenBlock.Swing.NONE), false);
        scene.idle(60);
        scene.markAsFinished();
    }

    public static void steaming(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("steaming", "Cooking in hot spring steam");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        var vent = new BlockPos(2, 1, 3);
        var steamer = vent.above();
        scene.world().showSection(util.select().position(vent), Direction.DOWN);
        scene.world().showSection(util.select().position(4, 1, 3), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(util.select().position(steamer), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(120)
            .text("Set a food steamer over a steam vent, a geyser, a magma block or a lit campfire. It needs no fuel.")
            .pointAt(util.vector().topOf(steamer)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(util.vector().topOf(steamer), Pointing.DOWN, 110).rightClick()
            .withItem(new ItemStack(HSItems.MANJU_DOUGH.get()));
        scene.overlay().showText(120)
            .text("Right-click with manju dough, an egg, vegetables or custard mix to put it in. Four fit at a time.")
            .pointAt(util.vector().topOf(steamer)).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntity(steamer, FoodSteamerBlockEntity.class, basket -> basket.show(new ItemStack(HSItems.MANJU_DOUGH.get())));
        scene.idle(130);
        scene.world().modifyBlockEntity(steamer, FoodSteamerBlockEntity.class, basket -> basket.show(new ItemStack(HSItems.ONSEN_MANJU.get())));
        scene.overlay().showText(120)
            .text("Food is done after 10 seconds, custard after 15. Right-click to take it out, or sneak to empty the steamer early.")
            .pointAt(util.vector().topOf(steamer)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().showSection(util.select().position(4, 2, 3), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(130)
            .text("An open flume or a hot river at 80 °C or more also gives enough steam. Hoppers can fill and empty the steamer.")
            .pointAt(util.vector().topOf(new BlockPos(4, 2, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    public static void shop(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("shop", "A shop in the hot spring town");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        var counter = new BlockPos(3, 1, 1);
        scene.world().showSection(util.select().position(counter), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(120)
            .text("Place a shop counter so an unemployed villager can become a shopkeeper.")
            .pointAt(util.vector().topOf(counter)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(130)
            .text("Shopkeepers sell bottled milk and manju first, then steamed eggs, vegetables and pudding as they gain experience.")
            .pointAt(util.vector().topOf(counter)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(120)
            .text("The shopkeepers of hot spring towns and bathhouses sell all of these from the start.")
            .independent(20).attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void milk(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bottled_milk", "Bottled Milk, Fruit and Coffee after a bath");
        showBath(scene, util);
        for (int x = 4; x <= 6; x++) {
            for (int z = 2; z <= 4; z++) {
                scene.world().setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), false);
            }
        }
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Buy Bottled Milk from a bath attendant at a bathhouse counter.")
            .independent(20);
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 125).rightClick()
            .withItem(new ItemStack(HSItems.BOTTLED_MILK.get()));
        scene.overlay().showText(125)
            .text("Finish drinking Bottled Milk during Afterglow to gain Happiness for five minutes.")
            .independent(150).attachKeyFrame();
        scene.idle(135);
        scene.overlay().showText(145)
            .text("Regeneration II, Resistance I, Fire Resistance I and Absorption IV all last five minutes.")
            .independent(20).attachKeyFrame();
        scene.idle(155);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.MAIJI_FRUIT.get()));
        scene.overlay().showText(125)
            .text("Maiji Fruit and Maiji Coffee give the same Happiness. Only bath attendants sell them, for one emerald a bottle.")
            .independent(150).attachKeyFrame();
        scene.idle(65);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.MAIJI_COFFEE.get()));
        scene.idle(70);
        scene.markAsFinished();
    }

    public static void herbs(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath_herbs", "Herb baths and yunohana paste");
        showBath(scene, util);
        pour(scene, 9000, 314.15);
        scene.idle(10);
        var bag = new BlockPos(5, 2, 4);
        scene.world().setBlock(bag, HSBlocks.HERB_BAG.get().defaultBlockState(), false);
        scene.world().showSection(util.select().position(bag), Direction.DOWN);
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, BathSpoutBlockEntity::refreshShape);
        scene.overlay().showText(130)
            .text("Craft a Herb Bag from string, white wool, a fern and a dandelion, and set it on the floor inside a bath of spring water. One bag scents the whole bath; green particles show it works. Break it to take it back.")
            .pointAt(util.vector().topOf(bag)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(120)
            .text("Soak for five seconds to gain Herbal Fragrance. It lasts about ten minutes after you leave and draws friendly mobs except villagers within ten blocks.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 50).rightClick()
            .withItem(new ItemStack(HSItems.YUNOHANA_PASTE.get()));
        scene.overlay().showText(130)
            .text("Yunohana Paste, crafted from a yunohana, a honey bottle and a clay ball, is used on its own in the air: it goes on your face for ten minutes of Radiant Skin.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    /** Yunohana stirred into the bath, and the fresh water that thins them out again. */
    public static void cloudyBath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("cloudy_bath", "Cloudy baths");
        showBath(scene, util);
        pour(scene, 9000, 314.15);
        scene.idle(10);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.LIME_YUNOHANA.get()));
        scene.overlay().showText(140)
            .text("Stir yunohana into a bath to cloud it: right-click the water or the spout. Each kind suits certain spring types, as its tooltip tells. This is a chloride spring, so Lime Yunohana suits it.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        stir(scene);
        scene.idle(120);
        scene.overlay().showText(140)
            .text("The more you put in, the less can be seen through the water, and a bather's body fades from sight below the surface. Four are enough for a full 3x3 bath one block deep; a larger bath takes more.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        for (int i = 0; i < 3; i++) {
            scene.idle(20);
            stir(scene);
        }
        scene.idle(90);
        scene.overlay().showText(130)
            .text("Fresh water thins it out. As water flows through the bath, it slowly clears again. Without a flow it stays cloudy.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        for (int i = 0; i < 40; i++) {
            scene.idle(3);
            pour(scene, 600, 314.15);
        }
        scene.idle(20);
        scene.overlay().showText(130)
            .text("Only the look of the water changes, not what it does. Plain Yunohana, which is sulfur, also dissolves in any water, and makes a sulfur spring of it. The spout posts a bath additive.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    private static void stir(CreateSceneBuilder scene) {
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.stirIn(net.createhotsprings.bath.CloudyMineral.LIME));
    }
}
