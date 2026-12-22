package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.client.StreamFilmElement;
import net.createhotsprings.flow.ChannelEffects;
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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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

    public static void artesian(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("artesian_well", "Artesian wells");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        var head = new BlockPos(3, 3, 3);
        scene.world().showSection(util.select().layersFrom(1), Direction.DOWN);
        scene.idle(15);
        scene.addInstruction(ponder -> ponder.addElement(StreamFilmElement.falls(new BoundingBox(1, 0, 1, 5, 4, 5))));
        var steam = scene.effects().simpleParticleEmitter(ChannelEffects.STEAM.get(), new Vec3(0, .03, 0));
        scene.effects().emitParticles(util.vector().topOf(head), steam, 1, 420);
        scene.overlay().showText(130)
            .text("Rarely, a spring under pressure rises in an old well of its own. Hot water always wells up through the stone head, falls from it on every side and runs off as a rill.")
            .pointAt(util.vector().topOf(head)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(110)
            .text("The basin around it is as hot as the chunk's spring. Measure it with a thermometer before stepping in.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 1))).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(130)
            .text("The Artesian Well Head is only masonry: set down elsewhere it stays dry. Draw the spring through a Wellhead of your own, with a Create pump or a Well Handle.")
            .pointAt(util.vector().topOf(head)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }
}
