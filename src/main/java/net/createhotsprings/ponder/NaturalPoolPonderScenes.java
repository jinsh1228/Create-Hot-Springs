package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.VentEffects;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.WaterTemperature;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A natural pool over a hot spring that wells up at the surface, and its spring vent (the natural_pool storyboard). */
public final class NaturalPoolPonderScenes {
    private static final BlockPos VENT = new BlockPos(1, 1, 3);
    private static final BlockPos CENTRE = new BlockPos(3, 1, 3);
    /** A simple sulfur spring at 72 °C, as mountain springs often are. */
    private static final SpringData SULFUR = new SpringData(Level.OVERWORLD, 0, 0, 345.15f, 6.6f, Map.of(Constituent.SODIUM, 80f,
        Constituent.CALCIUM, 30f, Constituent.HYDROGEN_CARBONATE, 150f, Constituent.CHLORIDE, 40f, Constituent.HYDROGEN_SULFIDE, 25f,
        Constituent.HYDROSULFIDE, 5f));

    private NaturalPoolPonderScenes() {
    }

    /** The stones are stained before the scene fills the pool. */
    private static void stain(CreateSceneBuilder scene) {
        scene.world().modifyBlockEntity(VENT, BathSpoutBlockEntity.class, vent -> {
            vent.refreshShape();
            vent.deposit().settle(SULFUR);
        });
    }

    static void pour(CreateSceneBuilder scene, int amount, double kelvin) {
        pour(scene, VENT, amount, kelvin);
    }

    static void pour(CreateSceneBuilder scene, BlockPos at, int amount, double kelvin) {
        scene.world().modifyBlockEntity(at, BathSpoutBlockEntity.class, vent -> {
            vent.refreshShape();
            vent.deposit().settle(SULFUR);
            var stack = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
            stack.set(HSComponents.SPRING.get(), SULFUR);
            vent.pour(WaterTemperature.with(stack, kelvin), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    public static void pool(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("spring_vent", "Natural pools and spring vents");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        stain(scene);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 1, 5), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(130)
            .text("Look high in the mountains for rare hot spring lakes. Hot springs in freezing air can disappear behind thick steam.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        for (int step = 1; step <= 6; step++) {
            pour(scene, 1500, SULFUR.sourceKelvin());
            scene.idle(6);
        }
        scene.overlay().showText(130)
            .text("Even a small natural pool immediately replaces any water drawn. If something has broken a natural basin before it ever filled, the vent closes the holes first.")
            .pointAt(util.vector().blockSurface(VENT, Direction.EAST)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(150)
            .text("The pool always stays at its local spring's source temperature. Different springs can have different temperatures. Goggles on the vent show the source temperature.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(160);
        scene.overlay().showText(150)
            .text("As much runs over the rim as wells up, so the pool is source flowing. You can bathe in it, add water to dilute the minerals, or set a drain in its floor.")
            .pointAt(util.vector().topOf(new BlockPos(5, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(160);
        scene.overlay().showText(140)
            .text("Its water has run over these stones since ancient times, so natural pools and hot spring lakes are found with the heaviest mineral deposits on their rims: yellow, reddish brown or white, by what the spring carries.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 5))).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.overlay().showText(100)
            .text("A Spring Vent cannot be crafted, and gives nothing back when broken.")
            .pointAt(util.vector().blockSurface(VENT, Direction.UP)).placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    public static void spouting(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("spouting_pool", "Vents that throw up their water");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.85f);
        scene.showBasePlate();
        scene.idle(10);
        var vent = new BlockPos(4, 1, 4);
        scene.world().showSection(util.select().layersFrom(1), Direction.DOWN);
        scene.idle(15);
        pour(scene, vent, 40000, SULFUR.sourceKelvin());
        double surface = 2.98;
        well(scene, vent, Direction.UP, surface, true, 500);
        var top = new Vec3(4.5, surface + 1.6, 4.5);
        scene.overlay().showText(130)
            .text("Rarely, a hot spring under pressure opens a pool of its own on level ground. An Upward Spring Vent in its bed throws the water about two blocks into the air.")
            .pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(140)
            .text("It is a natural pool like any other: it stays at its spring's temperature, never runs dry, and you can bathe in it. Measure the water with a thermometer before stepping in.")
            .pointAt(util.vector().topOf(new BlockPos(4, 2, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        scene.world().hideSection(util.select().fromTo(0, 1, 0, 8, 2, 2), Direction.NORTH);
        scene.idle(20);
        scene.overlay().showText(120)
            .text("The Upward Spring Vent lies in the floor, one block under the surface. It cannot be crafted, and gives nothing back when broken.")
            .pointAt(util.vector().topOf(vent)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void vents(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("lake_vents", "The many vents of a lake");
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(.75f);
        scene.showBasePlate();
        scene.idle(10);
        var vent = new BlockPos(1, 3, 5);
        scene.world().showSection(util.select().layersFrom(1), Direction.DOWN);
        scene.idle(15);
        pour(scene, vent, 200000, SULFUR.sourceKelvin());
        double surface = 3.98;
        var bed = new BlockPos(5, 0, 5);
        var shore = new BlockPos(9, 3, 5);
        well(scene, vent, Direction.EAST, surface, false, 430);
        well(scene, bed, Direction.UP, surface, false, 430);
        well(scene, shore, Direction.WEST, surface, false, 430);
        well(scene, new BlockPos(5, 3, 9), Direction.NORTH, surface, false, 430);
        scene.overlay().showText(150)
            .text("A hot spring lake is fed from several places at once: from the Spring Vent on its western shore, and from Small Spring Vents in the shore and on the bed. Look for bubbles and troubled water.")
            .pointAt(new Vec3(5.5, surface, 5.5)).placeNearTarget().attachKeyFrame();
        scene.idle(160);
        scene.overlay().showText(130)
            .text("Vents take on the look of the rock round them, so follow the bubbles to find them. A lone vent among other blocks shows its pale crust of minerals.")
            .pointAt(util.vector().blockSurface(shore, Direction.WEST)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(130)
            .text("Only the Spring Vent keeps the water and its temperature. Breaking a Small Spring Vent opens a hole in the shore like any other block.")
            .pointAt(util.vector().blockSurface(vent, Direction.EAST)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    /** What the bath shows at its vents in the world, where it ticks. */
    private static void well(CreateSceneBuilder scene, BlockPos vent, Direction facing, double surface, boolean spouting, int ticks) {
        var strike = VentEffects.strike(vent, facing, surface);
        scene.effects().emitParticles(strike, (level, x, y, z) -> VentEffects.bubble(level, vent, facing, surface, spouting, level.random.nextInt(3) == 0),
            .3f, ticks);
        scene.effects().emitParticles(strike, scene.effects().particleEmitterWithinBlockSpace(ChannelEffects.STEAM.get(), new Vec3(0, .02, 0)),
            spouting ? .5f : .2f, ticks);
    }
}
