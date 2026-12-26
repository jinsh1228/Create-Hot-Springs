package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.block.TowelBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.client.PaneSketchScene;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.WaterTemperature;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createhotsprings.item.HotSpringBucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Building a bath and filling it; soaking in it; keeping its water. All use the bath storyboard: a 3×3 bath with a spout, a pump and a drain. */
public final class BathPonderScenes {
    private static final BlockPos SPOUT = new BlockPos(1, 2, 3);
    private static final BlockPos DRAIN = new BlockPos(3, 1, 3);
    /** The strokes of the map sign for a hot spring: the pool and three plumes of steam, each as pairs of right and up. */
    private static final double[][] HOT_SPRING_SIGN = {
        {-.42, -.02, -.62, -.2, -.66, -.42, -.52, -.62, -.25, -.75, 0, -.79, .25, -.75, .52, -.62, .66, -.42, .62, -.2, .42, -.02},
        {-.3, -.42, -.38, -.2, -.22, .06, -.3, .32},
        {0, -.42, -.08, -.1, .08, .24, 0, .58},
        {.3, -.42, .22, -.2, .38, .06, .3, .32}};
    private static final BlockPos PUMP = new BlockPos(0, 2, 3);
    private static final BlockPos CENTRE = new BlockPos(3, 2, 3);
    /** A sodium chloride spring at 42 °C, standing for whatever spring fills the bath. */
    private static final SpringData SPRING = new SpringData(Level.OVERWORLD, 0, 0, 315.15f, 7.4f,
        Map.of(Constituent.SODIUM, 2400f, Constituent.CHLORIDE, 3600f));

    private BathPonderScenes() {
    }

    private static FluidStack hotSpringWater(int amount) {
        var stack = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
        stack.set(HSComponents.SPRING.get(), SPRING);
        return WaterTemperature.with(stack, 315.15);
    }

    /** The water as days of standing would leave it (Ponder's world does not run the days it takes). */
    private static void soil(CreateSceneBuilder scene, double dirt, double bacteria) {
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.soil(dirt, bacteria));
    }

    private static void empty(CreateSceneBuilder scene) {
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.water().remove(spout.water().amount()));
    }

    private static void pour(CreateSceneBuilder scene, int amount) {
        pour(scene, SPOUT, amount);
    }

    static void pour(CreateSceneBuilder scene, BlockPos at, int amount) {
        scene.world().modifyBlockEntity(at, BathSpoutBlockEntity.class, spout -> {
            spout.refreshShape();
            spout.pour(hotSpringWater(amount), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    public static void yuzu(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        var inlet = new BlockPos(1, 2, 3);
        scene.title("yuzu_bath", "A fragrant yuzu bath");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 8, 6, 8), Direction.DOWN);
        scene.idle(18);
        scene.world().modifyBlockEntity(inlet, BathSpoutBlockEntity.class, b -> {
            b.refreshShape();
            b.pour(WaterTemperature.with(hotSpringWater(9000), 313.15), IFluidHandler.FluidAction.EXECUTE);
        });
        scene.overlay().showText(65).text("Right-click ripe leaves to harvest yuzu.").pointAt(util.vector().centerOf(7, 3, 6));
        scene.idle(72);
        scene.overlay().showText(85).text("Right-click comfortable water to float one fruit at a time.").pointAt(util.vector().centerOf(3, 3, 3));
        for (int i = 0; i < 9; i++) {
            var p = new net.minecraft.world.phys.Vec3(2.6 + .78 * (i % 3), 3, 2.6 + .78 * (i / 3));
            scene.world().modifyBlockEntity(inlet, BathSpoutBlockEntity.class, b -> b.floatYuzu(p));
            scene.idle(8);
        }
        scene.idle(18);
        scene.overlay().showText(80).text("Even one fruit gives bathers Fragrance.");
        scene.idle(90);
        scene.markAsFinished();
    }

    public static void bath(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath", "Building a bath");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 1, 5), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(1, 2, 1, 5, 2, 5).substract(util.select().position(SPOUT)), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Wall a bath in with bath walls: stone, bricks, planks, logs and the like. The inside is 2×2 to 16×16, and one or two blocks deep all over.")
            .pointAt(util.vector().topOf(CENTRE.below())).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.world().showSection(util.select().position(SPOUT), Direction.EAST);
        scene.idle(10);
        scene.overlay().showText(100)
            .text("The Bath Spout is a block of the rim, level with the water, facing into the bath. Placed from inside the bath, it faces inward.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(110);

        scene.world().showSection(util.select().fromTo(0, 2, 2, 0, 2, 3), Direction.EAST);
        scene.idle(10);
        scene.world().setKineticSpeed(util.select().fromTo(0, 2, 2, 0, 2, 3), 64);
        for (int step = 0; step < 6; step++) {
            pour(scene, 1500);
            scene.idle(8);
        }
        scene.overlay().showText(120)
            .text("Pipes on its back, sides and top pour hot spring water and plain water in. Poured together they mix: the heat is kept, and added water dilutes the spring.")
            .pointAt(util.vector().centerOf(PUMP)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().setKineticSpeed(util.select().fromTo(0, 2, 2, 0, 2, 3), 0);
        scene.overlay().showText(100)
            .text("The water stands in the bath without any fluid blocks. Goggles on the spout show the water, its temperature and where it goes.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(110);

        scene.overlay().showControls(util.vector().topOf(DRAIN), Pointing.DOWN, 60).rightClick();
        scene.overlay().showText(120)
            .text("A Bath Drain in the floor lets water out to a pump below or beside it. Right-click with an empty hand to cycle through closed, drain, or overflow only.")
            .pointAt(util.vector().topOf(DRAIN)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(120)
            .text("Overflow only keeps the bath full while fresh water runs through it: what a full bath overflows comes out of the drain. Without one it runs over the rim.")
            .pointAt(util.vector().topOf(DRAIN)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        // Pour on into the full bath: with no drain taking it, the surplus runs over the rim and spreads over the floor.
        pour(scene, 9000);
        scene.overlay().showText(130)
            .text("With no drain to take it, what a full bath cannot hold runs over the rim and down the wall, and spreads over the floor in a thin, rippling film. A larger surplus reaches farther.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        for (int i = 0; i < 26; i++) {
            pour(scene, 60);
            scene.idle(5);
        }
        scene.overlay().showText(110)
            .text("A broken rim keeps the water until it is mended, but breaking the spout loses it.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    /** Water carried by hand: a bucketful out of a bath and into one. */
    public static void bucket(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("hot_spring_bucket", "Carrying hot spring water in a bucket");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 2, 5), Direction.DOWN);
        scene.idle(10);
        pour(scene, 6000);
        scene.idle(10);
        scene.overlay().showControls(util.vector().topOf(CENTRE.below()), Pointing.DOWN, 90).rightClick().withItem(new ItemStack(Items.BUCKET));
        scene.idle(10);
        scene.world().modifyBlockEntity(SPOUT, BathSpoutBlockEntity.class, spout -> spout.drain(1000, IFluidHandler.FluidAction.EXECUTE));
        scene.overlay().showText(120)
            .text("Use an empty bucket on the water of a bath to take 1000 mB of it. The bucket keeps the temperature, the minerals and the state of the water.")
            .pointAt(util.vector().topOf(CENTRE.below())).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(120)
            .text("Natural pools, hot spring lakes, hot rivers and cold springs fill buckets too, and never run dry. So does a running flume: what flows beyond it then pauses for 1000 mB.")
            .independent(20).attachKeyFrame();
        scene.idle(130);
        var bucket = HotSpringBucketItem.of(hotSpringWater(1000));
        scene.overlay().showControls(util.vector().blockSurface(SPOUT, Direction.UP), Pointing.DOWN, 90).rightClick().withItem(bucket);
        scene.idle(10);
        pour(scene, 1000);
        scene.overlay().showText(130)
            .text("Use the full bucket on a bath spout, on the water of a bath or on a flume to pour it in. With Create, tanks fill and empty it too.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        var ground = new BlockPos(5, 1, 0);
        scene.overlay().showControls(util.vector().topOf(ground.below()), Pointing.DOWN, 60).rightClick().withItem(bucket);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 1, 0), Direction.UP);
        for (int away = 0; away < 5; away++) {
            var water = HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(HotStreamBlock.SPILLED, true).setValue(HotStreamBlock.AMOUNT, 8 - away);
            scene.world().setBlock(ground.west(away), water.setValue(HotStreamBlock.POURED, away == 0), false);
            if (away == 1) {
                scene.world().setBlock(ground.east(), water, false);
            }
            scene.idle(5);
        }
        scene.overlay().showText(140)
            .text("Use it on the ground to place the water like ordinary water. It stays as hot and as rich, and runs up to seven blocks. An empty bucket used where it was placed takes all of it up again.")
            .pointAt(util.vector().topOf(ground.below())).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.markAsFinished();
    }

    public static void care(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath_care", "Keeping the bath water");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 3, 6), Direction.DOWN);
        pour(scene, 9000);
        scene.idle(20);
        scene.overlay().showText(120)
            .text("Bath water gives its heat to the air: faster under the open sky, in cold biomes and in shallow water. A roof over it halves the loss.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(130);

        soil(scene, 40, 35);
        scene.idle(10);
        scene.overlay().showText(130)
            .text("Bathers and the open sky dirty the water, and bacteria grow in warm dirty water, fastest at 36 °C. Murky water halves the effects of a soak.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        soil(scene, 60, 85);
        scene.idle(10);
        scene.overlay().showText(100)
            .text("Rotten water heals nothing: it poisons and sickens whoever gets in.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget();
        scene.idle(110);

        scene.overlay().showControls(util.vector().topOf(DRAIN), Pointing.DOWN, 60).rightClick();
        scene.idle(10);
        empty(scene);
        scene.idle(20);
        pour(scene, 9000);
        scene.overlay().showText(110)
            .text("Change it: drain the bath and fill it again. Fresh water starts clean.")
            .pointAt(util.vector().topOf(DRAIN)).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.world().setKineticSpeed(util.select().fromTo(0, 2, 2, 0, 2, 3), 64);
        for (int step = 0; step < 5; step++) {
            pour(scene, 200);
            scene.idle(10);
        }
        scene.overlay().showText(140)
            .text("Or let spring water flow through it: what a full bath overflows leaves by an overflow drain or the rim, and takes dirt and bacteria with it. Untreated spring water flowing through lengthens the effects by a quarter.")
            .pointAt(util.vector().centerOf(PUMP)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.world().setKineticSpeed(util.select().fromTo(0, 2, 2, 0, 2, 3), 0);

        scene.overlay().showText(140)
            .text("Leave one solid block under the spout, then light a campfire or Blaze Burner below it. With Create, a boiler (a water-filled fluid tank over a Blaze Burner) works too. More water takes longer to heat. Stop heating at 38–42 °C.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showText(130)
            .text("Or heat it: water at 60 °C or more holds no live bacteria. Draw it from the drain, heat it and pour it back, or warm the whole bath past 60 °C for a minute.")
            .pointAt(util.vector().topOf(DRAIN)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(130)
            .text("Goggles on the spout show the state of the water, its residual chlorine and the notice: spring water flowing through, water added, heated, circulated, disinfected.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(120)
            .text("Standing water also loses its iron(II), iodide, hydrogen sulfide, carbon dioxide and radon with time; fresh spring water brings them back.")
            .independent(20);
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void towel(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("towel", "Drying off after a bath");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 3, 6), Direction.DOWN);
        pour(scene, 9000);
        scene.idle(20);
        scene.overlay().showText(100)
            .text("Leaving a bath leaves you Wet for two minutes: your hair, skin and clothes glisten and dry little by little. Left to dry on its own, you cool down and catch a cold with a 10 %% chance.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.TOWEL.get()));
        scene.overlay().showText(110)
            .text("Use a Towel to wipe yourself dry and the Wet effect ends at once. Three white carpets in a row make one.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.WET_TOWEL.get()));
        scene.overlay().showText(130)
            .text("The towel is wet afterwards. Carry it outdoors in the daytime, or beside a campfire, furnace or sauna stove, and it dries in a minute (half that by a fire).")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        var dry = util.grid().at(2, 1, 0);
        var wet = util.grid().at(4, 1, 0);
        scene.world().setBlock(dry, HSBlocks.TOWEL.get().defaultBlockState().setValue(TowelBlock.FACING, Direction.NORTH), false);
        scene.world().setBlock(wet, HSBlocks.WET_TOWEL.get().defaultBlockState().setValue(TowelBlock.FACING, Direction.NORTH), false);
        scene.overlay().showText(130)
            .text("A towel can be set down on a block; sneak to do so while you are wet. A wet one dries where it lies, outdoors by day or beside a fire.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).withItem(new ItemStack(HSItems.TOWEL.get()));
        scene.overlay().showText(100)
            .text("Get into a bath with a towel in your hand and it gets wet. That is bad manners.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        var bather = scene.world().createEntity(level -> stand(level, 3.5, 2, 3.5, EquipmentSlot.HEAD, new ItemStack(HSItems.TOWEL.get())));
        scene.overlay().showControls(util.vector().topOf(CENTRE), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.TOWEL.get()));
        scene.overlay().showText(130)
            .text("While you are dry, right-click the air to lay the towel on your head, or put a dry or wet one in the helmet slot. There it stays out of the water.")
            .pointAt(util.vector().topOf(CENTRE.above())).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.world().modifyEntity(bather, entity -> entity.discard());
        scene.overlay().showText(130)
            .text("A cold slows you and tires you. Bathing with it only makes it worse: it lasts longer, you are weakened and the bath gives no benefit.")
            .independent(20).attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    /** An armor stand that faces the viewer and wears {@code stack}. */
    static ArmorStand stand(Level level, double x, double y, double z, EquipmentSlot slot, ItemStack stack) {
        var stand = new ArmorStand(level, x, y, z);
        stand.setYRot(180);
        stand.yRotO = 180;
        stand.setYBodyRot(180);
        stand.setYHeadRot(180);
        stand.setShowArms(true);
        stand.setNoBasePlate(true);
        stand.setItemSlot(slot, stack);
        return stand;
    }

    public static void bathing(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("bathing", "Soaking in a hot spring");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 3, 6), Direction.DOWN);
        pour(scene, 9000);
        scene.idle(20);
        scene.overlay().showText(90)
            .text("Stand in at least half a block of water to soak. Step in for a gentle slosh or jump in for a big splash. Getting in clears harmful effects, except a cold, overheating and the nausea and weakness it leaves. In deep water you sink and swim as in any other: sneak to dive, jump to rise.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(130)
            .text("Only therapeutic water from 38 °C to below 42 °C grants Regeneration. Afterglow and spring effects can still last after bathing.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(100)
            .text("The longer the soak, the longer the effects, up to two minutes in the water.")
            .independent(20);
        scene.idle(110);
        scene.overlay().showText(140)
            .text("38 to 42 °C is comfortable. Cooler water weakens the effects, and below 34 °C leaves no Afterglow. Hotter water overheats you sooner, and from 44 °C it scalds.")
            .independent(20).attachKeyFrame();
        scene.idle(150);
        scene.overlay().showText(200)
            .text("At 40 °C in a non-hypertonic bath, 6 min brings Slowness, Weakness and Mining Fatigue. Nausea starts at 9 min. At 12 min you lose half a heart every 2 seconds. Get out to stop the damage.")
            .independent(20).attachKeyFrame();
        scene.idle(210);
        scene.overlay().showControls(util.vector().blockSurface(SPOUT, Direction.UP), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(HSItems.ANALYSIS_SHEET.get()));
        scene.overlay().showText(130)
            .text("Post the analysis sheet of the bath's spring on the spout and goggles name the spring type. A Display Link shows the temperature, type and water.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showControls(util.vector().blockSurface(SPOUT, Direction.UP), Pointing.DOWN, 60).rightClick()
            .withItem(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE));
        scene.overlay().showText(200)
            .text("A Glass Bottle used on the spout fills a Bottle of Hot Spring Water you can drink. Fresh water gives the spring's effects for a shorter time. Slightly dirty water may cause Nausea, dirty water always causes Nausea and Poison, and rotten water poisons for longer.")
            .pointAt(util.vector().blockSurface(SPOUT, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(210);
        // Last, so the numbers of the texts above stay the same without Cold Sweat.
        if (net.createhotsprings.compat.ColdSweat.isLoaded()) {
            scene.overlay().showText(150)
                .text("With Cold Sweat, any bath of 34 °C or more leaves Warmth: longer the longer you soak, up to 10 minutes after 2. While it lasts, you never freeze in the cold.")
                .independent(20).attachKeyFrame();
            scene.idle(160);
        }
        scene.markAsFinished();
    }

    /** The bath raised on a plinth, with Create's boiler (a fluid tank over a Blaze Burner) two blocks under the spout. */
    public static void boiler(SceneBuilder builder, SceneBuildingUtil util) {
        var spout = new BlockPos(1, 4, 3);
        var tank = new BlockPos(1, 2, 3);
        var burner = new BlockPos(1, 1, 3);
        var scene = new CreateSceneBuilder(builder);
        scene.title("bath_boiler", "Heating a bath with a boiler");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 4, 5).substract(util.select().fromTo(1, 1, 3, 1, 2, 3)), Direction.DOWN);
        scene.idle(10);
        pour(scene, spout, 9000);
        scene.idle(20);
        scene.overlay().showText(110)
            .text("With Create, a boiler heats the bath. The block under the spout is a wall block, and two blocks under the spout stands a fluid tank.")
            .pointAt(util.vector().centerOf(tank)).placeNearTarget().attachKeyFrame();
        scene.world().showSection(util.select().position(tank), Direction.EAST);
        scene.idle(120);
        scene.world().showSection(util.select().position(burner), Direction.UP);
        scene.idle(10);
        scene.overlay().showText(110)
            .text("Put a Blaze Burner under the tank and fill the tank with water. Other heat sources Create counts for boilers add to it.")
            .pointAt(util.vector().centerOf(burner)).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntity(tank, com.simibubi.create.content.fluids.tank.FluidTankBlockEntity.class,
            be -> be.getTankInventory().fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 8000), IFluidHandler.FluidAction.EXECUTE));
        scene.idle(120);
        scene.overlay().showText(140)
            .text("While the tank holds water, it gives the bath the heat of a normal Blaze Burner for every heat source under it: 418 J/tick, 836 J/tick for a seething one. The water is not used up. An empty tank gives no heat. Stop heating at 38–42 °C.")
            .pointAt(util.vector().blockSurface(spout, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.markAsFinished();
    }

    public static void hinoki(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("hinoki", "Building a hinoki bath");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        var floor = util.select().fromTo(1, 1, 1, 5, 1, 5);
        var rim = util.select().fromTo(1, 2, 1, 5, 2, 5);
        scene.world().modifyBlocks(floor.substract(util.select().position(DRAIN)), state -> Blocks.BIRCH_PLANKS.defaultBlockState(), false);
        scene.world().modifyBlocks(rim.substract(util.select().position(SPOUT)),
            state -> state.isAir() ? state : Blocks.STRIPPED_OAK_LOG.defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 1, 5), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
            .text("Build the floor from planks or logs. A drain may remain in the floor.")
            .pointAt(util.vector().topOf(DRAIN)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(1, 2, 1, 5, 2, 5), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("Use wood for all inner walls, including the lower row of a deep bath. Leave the spout in place.")
            .pointAt(util.vector().topOf(SPOUT)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        for (int step = 0; step < 6; step++) {
            pour(scene, 1500);
            scene.idle(5);
        }
        scene.overlay().showText(110)
            .text("Soak in the hinoki bath for Luck I. The effect lasts five minutes after leaving.")
            .pointAt(util.vector().centerOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    public static void ventilation(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("ventilation", "Venting a bathhouse");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        var vent = new BlockPos(3, 6, 3);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 6, 5), Direction.DOWN);
        scene.world().setBlock(vent, Blocks.BIRCH_PLANKS.defaultBlockState(), false);
        scene.idle(15);
        pour(scene, 9000);
        scene.overlay().showText(80).text("Steam builds up under a sealed ceiling.")
            .pointAt(util.vector().centerOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().setBlock(vent, Blocks.AIR.defaultBlockState(), true);
        scene.overlay().showText(80).text("Leave a path through the ceiling to let steam escape.")
            .pointAt(util.vector().topOf(vent)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().setBlock(vent, Blocks.BIRCH_PLANKS.defaultBlockState(), false);
        scene.world().hideSection(util.select().fromTo(1, 6, 1, 5, 6, 4), Direction.UP);
        scene.idle(15);
        var fan = new BlockPos(3, 4, 5);
        scene.world().setBlock(fan, HSBlocks.VENTILATION_FAN.get()
            .defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH), true);
        scene.overlay().showText(120).text("Alternatively, install a fan on the ceiling or high on a wall, with the blades facing into the room.")
            .pointAt(util.vector().centerOf(fan)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void condensation(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("condensation", "Humidity and condensation");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.85f);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 2, 6), Direction.DOWN);
        scene.idle(5);
        // The near walls and the roof stay out of sight.
        scene.world().showSection(util.select().fromTo(2, 3, 5, 5, 5, 5), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(5, 3, 2, 5, 5, 4), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(2, 6, 5, 5, 6, 5), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(5, 6, 2, 5, 6, 4), Direction.DOWN);
        scene.idle(15);
        pour(scene, 9000);
        scene.idle(60);
        scene.overlay().showText(120)
            .text("A bath in a closed room fills the air with steam and damp. On a cold day, the windows fog over on the side of the room.")
            .pointAt(util.vector().blockSurface(new BlockPos(3, 4, 5), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(110)
            .text("Drops gather under the ceiling. Now and then one falls, with one sound on the water and another on the floor.")
            .pointAt(util.vector().of(3.5, 5.9, 3.5)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        var thermometer = new BlockPos(2, 5, 4);
        scene.world().setBlock(thermometer, HSBlocks.SAUNA_THERMOMETER.get().defaultBlockState(), false);
        scene.world().showSection(util.select().position(thermometer), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().centerOf(thermometer), Pointing.DOWN, 60).rightClick();
        scene.overlay().showText(100)
            .text("Hang a Sauna Thermometer in the bathroom and use it to read the temperature and humidity of the air.")
            .pointAt(util.vector().centerOf(thermometer)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        var glass = util.vector().of(3.5, 4, 5);
        scene.overlay().showControls(glass, Pointing.UP, 100).rightClick();
        scene.overlay().showText(120)
            .text("Hold right-click on fogged glass with an empty hand and move your view to draw on it. The drawing fogs over again after about five minutes.")
            .pointAt(util.vector().of(3.5, 4.6, 5)).placeNearTarget().attachKeyFrame();
        scene.idle(10);
        for (var stroke : HOT_SPRING_SIGN) {
            for (int i = 2; i < stroke.length; i += 2) {
                var from = glass.add(-stroke[i - 2], stroke[i - 1], 0);
                var to = glass.add(-stroke[i], stroke[i + 1], 0);
                scene.addInstruction(ponder -> PaneSketchScene.draw(ponder.getWorld(), SPOUT, Direction.NORTH, from, to));
                scene.idle(2);
            }
            scene.idle(3);
        }
        scene.idle(95);
        var fan = new BlockPos(4, 5, 5);
        scene.world().setBlock(fan, HSBlocks.VENTILATION_FAN.get().defaultBlockState()
            .setValue(DirectionalBlock.FACING, Direction.NORTH), true);
        scene.overlay().showText(150)
            .text("Air the room through a hole in the ceiling or with a fan: the steam leaves first, then the windows clear little by little and the drops cease.")
            .pointAt(util.vector().centerOf(fan)).placeNearTarget().attachKeyFrame();
        scene.idle(230);
        scene.markAsFinished();
    }
}
