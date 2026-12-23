package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SummitPoolGameTests {
    @GameTest(template = "empty")
    public static void summitRequiresReliefInAllDirections(GameTestHelper h) {
        int x = -128;
        int z = 80;
        h.assertTrue(AlpinePool.summitTerrain(x, z, 32, 27, 190,
            (px, pz) -> 205 - (int) (Math.hypot(px - x, pz - z) * .55)),
            "A rounded mountain top falls away beyond the proposed shoreline");
        h.assertTrue(!AlpinePool.summitTerrain(x, z, 32, 27, 190,
            (px, pz) -> 190 + (px - x) / 2),
            "A high mountainside rises on one side");
        h.assertTrue(!AlpinePool.summitTerrain(x, z, 32, 27, 190,
            (px, pz) -> 190),
            "A high plateau has insufficient surrounding relief");
        h.assertTrue(!AlpinePool.summitTerrain(x, z, 32, 27, 190,
            (px, pz) -> 190 + (int) (Math.hypot(px - x, pz - z) * .4)),
            "A high valley is surrounded by taller terrain");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void summitSitesRemainInsideTheirGridCell(GameTestHelper h) {
        int gridX = -2;
        int gridZ = -1;
        int width = AlpinePool.GRID_CHUNKS;
        for (int dx : new int[] {2, 5}) {
            for (int dz : new int[] {3, 8}) {
                var anchor = new ChunkPos(gridX * width + dx, gridZ * width + dz);
                var centre = new BlockPos(anchor.getMiddleBlockX() + 34, 193, anchor.getMiddleBlockZ());
                var site = new AlpinePool.Site(centre, 34, 30, 1.2, SpringRegion.PEAKS, AlpinePool.Kind.SUMMIT);
                h.assertTrue(site.summit(), "Summit plans expose their classification");
                h.assertTrue(new ChunkPos(site.vent()).equals(anchor), "The vent retains the source chunk");
                for (int cx = gridX * width - 1; cx <= (gridX + 1) * width; cx++) {
                    for (int cz = gridZ * width - 1; cz <= (gridZ + 1) * width; cz++) {
                        if (Math.floorDiv(cx, width) != gridX || Math.floorDiv(cz, width) != gridZ) {
                            h.assertTrue(!site.intersects(new ChunkPos(cx, cz)), "The apron stays within its survey grid");
                        }
                    }
                }
            }
        }
        h.assertTrue(!new AlpinePool.Site(new BlockPos(0, 145, 0), 32, 27, 0, SpringRegion.PEAKS).summit(),
            "Existing slope sites retain their classification");
        h.succeed();
    }
}
