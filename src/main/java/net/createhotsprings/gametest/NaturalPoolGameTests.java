package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.worldgen.SpringPool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Natural pools over hot springs that well up at the surface, and their spring vents. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class NaturalPoolGameTests {
    @GameTest(template = "empty")
    public static void terrainRegions(GameTestHelper h) {
        var low = SpringRegion.LOWLAND;
        var access = h.getLevel().registryAccess();
        var biomes = access.registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        if (net.neoforged.fml.ModList.get().isLoaded("tectonic")) {
            h.assertTrue(SpringSources.tectonic(access), "Detect the Tectonic terrain pack");
        }
        for (var entry : Map.of("volcanic_crater", SpringRegion.PEAKS, "granite_cliffs", SpringRegion.STONY_PEAKS,
            "alpine_highlands", SpringRegion.FOOTHILLS, "cave/thermal_caves", SpringRegion.NONE,
            "skylands_summer", SpringRegion.NONE, "unknown", low).entrySet()) {
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("terralith", entry.getKey());
            h.assertTrue(SpringRegion.terrainRegion(id, low) == entry.getValue(), id.toString());
            if (net.neoforged.fml.ModList.get().isLoaded("terralith") && !id.getPath().equals("unknown")) {
                var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id);
                h.assertTrue(SpringRegion.of(biomes.getHolderOrThrow(key)) == entry.getValue(), "Loaded biome " + id);
            }
        }
        h.assertTrue(low.atElevation(96, true) == SpringRegion.FOOTHILLS && low.atElevation(95, true) == low
            && low.atElevation(170, false) == low && SpringRegion.NONE.atElevation(200, true) == SpringRegion.NONE,
            "Elevation only changes eligible Tectonic highlands");
        h.succeed();
    }

    /** The middle of the pool, at the height of the water. */
    private static final BlockPos CENTRE = new BlockPos(3, 2, 2);

    private static SpringSource placeSpring(GameTestHelper h, BlockPos vent, double celsius, int yield) {
        var chunk = new ChunkPos(h.absolutePos(vent));
        var data = new SpringData(h.getLevel().dimension(), chunk.x, chunk.z, (float) (celsius + 273.15), 2.4f,
            Map.of(Constituent.HYDROGEN, 3f, Constituent.SULFATE, 900f, Constituent.CALCIUM, 120f, Constituent.METASILICIC_ACID, 150f));
        var source = new SpringSource(data, yield, false, SpringRegion.PEAKS, SpringArchetype.ACIDIC, true);
        SpringSources.get(h.getLevel()).place(chunk, Optional.of(source));
        return source;
    }

    @GameTest(template = "empty", batch = "natural_pool", timeoutTicks = 200)
    public static void aNaturalPoolIsAWholeBathThatItsVentFillsAndKeepsFlowing(GameTestHelper h) {
        var level = h.getLevel();
        var site = new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST);
        SpringPool.build(level, site, SpringRegion.PEAKS, RandomSource.create(7));
        var ventPos = CENTRE.relative(Direction.WEST, 2);
        h.assertBlockPresent(HSBlocks.SPRING_VENT.get(), ventPos);
        var spring = placeSpring(h, ventPos, 70, 6);
        h.runAfterDelay(25, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(ventPos);
            h.assertTrue(vent.vent() && vent.shape().whole(), "The pool is a whole bath: " + vent.shape());
            h.assertTrue(vent.shape().columns().size() == 9 && vent.shape().depth() == 1, "3×3, one deep: " + vent.shape());
            h.assertTrue(vent.water().amount() == vent.capacity(), "The vent filled the pool: " + vent.water().amount());
            h.assertTrue(vent.water().mainSpring().isPresent() && vent.water().mainSpring().get().equals(spring.data()),
                "With its chunk's spring water");
            double settled = vent.settledKelvin(spring);
            double ambient = vent.surroundings().ambientKelvin();
            h.assertTrue(settled > ambient + 5 && settled < spring.data().sourceKelvin() - 1,
                "It settles between the air and the source: " + (settled - 273.15) + " °C");
            h.assertTrue(Math.abs(vent.water().kelvin() - settled) < 0.5, "Filled at the settled temperature: " + (vent.water().kelvin() - 273.15));
            long poured = vent.ledger().poured();
            // Snow falling into warm water melts rather than breaking the pool.
            h.setBlock(CENTRE, Blocks.SNOW);
            h.runAfterDelay(100, () -> {
                h.assertBlockPresent(Blocks.AIR, CENTRE);
                h.assertTrue(vent.shape().whole(), "Still whole after the snow: " + vent.shape());
                var ledger = vent.ledger();
                // 6 × 0.5 mB/t over 100 ticks is 300 mB, poured in steps of a second.
                long trickle = ledger.poured() - poured;
                h.assertTrue(trickle == 300, "The vent trickles on: " + trickle + " mB");
                h.assertTrue(ledger.spilled() > 0 && vent.water().amount() == vent.capacity(), "And as much runs over the rim: " + ledger);
                h.assertTrue(vent.labels().contains(BathSpoutBlockEntity.Label.SOURCE_FLOWING), "源泉かけ流し: " + vent.labels());
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty")
    public static void theTrickleSettlesWhereItsHeatMeetsTheCooling(GameTestHelper h) {
        var around = new BathHygiene.Surroundings(288.15, 1, false, 9, 0);
        double hot = BathHygiene.settledKelvin(0.4, 363.15, around, 1);
        double trickle = BathHygiene.settledKelvin(0.04, 363.15, around, 1);
        double none = BathHygiene.settledKelvin(0, 363.15, around, 1);
        h.assertTrue(hot > trickle && trickle > none && Math.abs(none - 288.15) < 1e-6,
            "More inflow keeps it hotter: " + hot + " " + trickle + " " + none);
        // At balance the inflow's heat equals what the surface gives off.
        double renewal = 0.4 / 9000;
        double cooling = BathHygiene.coolingRate(around, 1);
        h.assertTrue(Math.abs(renewal * (363.15 - hot) - cooling * (hot - 288.15)) < 1e-9, "Balanced at " + hot);
        var covered = new BathHygiene.Surroundings(288.15, 0, 1, false, 9, 0);
        h.assertTrue(BathHygiene.settledKelvin(0.4, 363.15, covered, 1) > hot, "A cover keeps it hotter");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "natural_pool_vent")
    public static void theVentIsASpoutOfItsBath(GameTestHelper h) {
        var vent = HSBlocks.SPRING_VENT.get().defaultBlockState();
        h.assertTrue(BathShape.spout(vent) && BathShape.wall(vent), "A vent is a spout and a wall of its bath");
        // Every region's rim and floor are bath walls, so every pool is whole.
        for (var region : SpringRegion.values()) {
            var materials = SpringPool.Materials.of(region);
            h.assertTrue(BathShape.wall(materials.floor().defaultBlockState()), region.id() + " floor " + materials.floor());
            for (var rim : materials.rim()) {
                h.assertTrue(BathShape.wall(rim.defaultBlockState()), region.id() + " rim " + rim);
            }
        }
        // The world generator's look-up is the level's spring.
        var sources = SpringSources.get(h.getLevel());
        for (int x = 0; x < 6; x++) {
            var chunk = new ChunkPos(7000 + x, 7000);
            sources.clearCache();
            h.assertTrue(SpringSources.generated(h.getLevel(), chunk).equals(sources.source(chunk)), "The same spring at " + chunk);
        }
        h.succeed();
    }
}
