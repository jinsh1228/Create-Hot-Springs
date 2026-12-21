package net.createhotsprings.gametest;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.effect.ScentReactions;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class ScentReactionGameTests {
    private static Player player(GameTestHelper h, BlockPos pos) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 center = Vec3.atBottomCenterOf(h.absolutePos(pos));
        player.setPos(center.x, center.y, center.z);
        return player;
    }

    private static int goals(Mob mob) {
        return mob.goalSelector.getAvailableGoals().size();
    }

    private static void odor(Player player, int amplifier) {
        player.removeEffect(HSMobEffects.BODY_ODOR);
        player.addEffect(new MobEffectInstance(HSMobEffects.BODY_ODOR, 200, amplifier));
    }

    private static void pathAway(GameTestHelper h, Mob mob, Player player) {
        var path = mob.getNavigation().getPath();
        h.assertTrue(path != null && path.getEndNode() != null, "The mob has an escape path");
        var end = path.getEndNode();
        h.assertTrue(player.distanceToSqr(end.x + 0.5, end.y, end.z + 0.5) > mob.distanceToSqr(player),
            "The escape path leads away from the player");
    }

    @GameTest(template = "empty", batch = "scent_ranges")
    public static void odorAmplifiersExtendTheRange(GameTestHelper h) {
        var cow = h.spawn(EntityType.COW, new BlockPos(13, 1, 2));
        Player player = player(h, new BlockPos(1, 1, 2));
        h.runAfterDelay(2, () -> {
            int normal = goals(cow);
            cow.setPos(player.getX() + 8, player.getY(), player.getZ());
            odor(player, 0);
            ScentReactions.react(cow, List.of(player));
            h.assertTrue(goals(cow) == normal, "Odor I cannot reach eight blocks");
            odor(player, 1);
            ScentReactions.react(cow, List.of(player));
            h.assertTrue(goals(cow) == normal + 1, "Odor II reaches eight blocks");

            cow.setPos(player.getX() + 12, player.getY(), player.getZ());
            ScentReactions.react(cow, List.of(player));
            h.assertTrue(goals(cow) == normal, "Odor II cannot reach twelve blocks");
            odor(player, 2);
            ScentReactions.react(cow, List.of(player));
            h.assertTrue(goals(cow) == normal + 1, "Odor III reaches twelve blocks");

            cow.setPos(player.getX() + 15, player.getY(), player.getZ());
            ScentReactions.react(cow, List.of(player));
            h.assertTrue(goals(cow) == normal, "Even odor III cannot reach fifteen blocks");

            cow.setPos(player.getX() + 12, player.getY(), player.getZ());
            ScentReactions.react(cow, List.of(player));
            player.removeEffect(HSMobEffects.BODY_ODOR);
            ScentReactions.react(cow, List.of(player));
            h.assertTrue(goals(cow) == normal, "Removing odor restores the original AI goals");
            h.succeed();
        });
    }

    // Mock players are not registered in the level, so supply their scents during the movement check.
    private static void allowMovement(GameTestHelper h, Mob mob, List<Player> players, Runnable check) {
        for (int tick = 1; tick <= 15; tick++) {
            h.runAfterDelay(tick, () -> ScentReactions.react(mob, players));
        }
        h.runAfterDelay(16, check);
    }

    @GameTest(template = "empty", batch = "scent_hostile")
    public static void nearestOdorRepelsHostileMobsAndOverridesFragrance(GameTestHelper h) {
        var zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(7, 2, 2));
        Player near = player(h, new BlockPos(5, 2, 2));
        Player far = player(h, new BlockPos(14, 2, 2));
        Player fragrance = player(h, new BlockPos(8, 2, 2));
        odor(near, 0);
        odor(far, 2);
        fragrance.addEffect(new MobEffectInstance(HSMobEffects.FRAGRANCE, 200));
        zombie.setOnGround(true);
        h.runAfterDelay(5, () -> {
            h.assertTrue(zombie.onGround(), "The zombie stands on the test floor (ticks: " + zombie.tickCount
                + ", position: " + zombie.position() + ", below: " + h.getLevel().getBlockState(zombie.blockPosition().below()) + ")");
            int normal = goals(zombie);
            ScentReactions.react(zombie, List.of(far, fragrance, near));
            h.assertTrue(goals(zombie) == normal + 1, "Hostile mobs also react to odor");
            pathAway(h, zombie, near);
            var end = zombie.getNavigation().getPath().getEndNode();
            h.assertTrue(end.x + 0.5 > zombie.getX(), "The nearest odor determines the direction of flight");
            double startX = zombie.getX();
            allowMovement(h, zombie, List.of(far, fragrance, near), () -> {
                h.assertTrue(zombie.getX() > startX + 0.5, "The zombie actually moves away from the nearest odor");

                near.removeEffect(HSMobEffects.BODY_ODOR);
                far.removeEffect(HSMobEffects.BODY_ODOR);
                ScentReactions.react(zombie, List.of(far, fragrance, near));
                h.assertTrue(goals(zombie) == normal, "A hostile mob ignores fragrance");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "scent_fragrance")
    public static void fragranceAttractsPassiveMobsAndOdorTakesPrecedence(GameTestHelper h) {
        var cow = h.spawn(EntityType.COW, new BlockPos(6, 2, 2));
        Player fragrance = player(h, new BlockPos(12, 2, 2));
        Player smelly = player(h, new BlockPos(11, 2, 2));
        fragrance.addEffect(new MobEffectInstance(HSMobEffects.FRAGRANCE, 200));
        cow.setOnGround(true);
        h.runAfterDelay(5, () -> {
            h.assertTrue(cow.onGround(), "The cow stands on the test floor (ticks: " + cow.tickCount
                + ", position: " + cow.position() + ", below: " + h.getLevel().getBlockState(cow.blockPosition().below()) + ")");
            int normal = goals(cow);
            fragrance.setPos(cow.getX() + 11, cow.getY(), cow.getZ());
            ScentReactions.react(cow, List.of(fragrance));
            h.assertTrue(goals(cow) == normal, "Fragrance cannot reach eleven blocks");
            fragrance.setPos(cow.getX() + 6, cow.getY(), cow.getZ());
            ScentReactions.react(cow, List.of(fragrance));
            var path = cow.getNavigation().getPath();
            h.assertTrue(path != null && path.getEndNode() != null, "Fragrance provides an approach path");
            h.assertTrue(path.getEndNode().x + 0.5 > cow.getX(), "The cow approaches the fragrant player");
            double startX = cow.getX();
            allowMovement(h, cow, List.of(fragrance), () -> {
                h.assertTrue(cow.getX() > startX + 0.5, "The cow actually approaches the fragrance");

                odor(smelly, 0);
                ScentReactions.react(cow, List.of(fragrance, smelly));
                pathAway(h, cow, smelly);
                h.assertTrue(cow.getNavigation().getPath().getEndNode().x + 0.5 < cow.getX(),
                    "Odor takes precedence over fragrance");
                h.assertTrue(goals(cow) == normal + 1, "Reactions reuse the temporary goal");

                double turnX = cow.getX();
                allowMovement(h, cow, List.of(fragrance, smelly), () -> {
                    h.assertTrue(cow.getX() < turnX - 0.5, "The cow actually turns and flees from odor");
                    cow.setNoAi(true);
                    ScentReactions.react(cow, List.of(fragrance, smelly));
                    h.assertTrue(goals(cow) == normal, "Disabled AI releases the reaction");
                    h.assertTrue(cow.getNavigation().getPath() == null, "The reaction's path is released");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty", batch = "scent_slime")
    public static void slimeUsesItsOwnMovementReaction(GameTestHelper h) {
        var slime = h.spawn(EntityType.SLIME, new BlockPos(7, 1, 2));
        Player smelly = player(h, new BlockPos(5, 1, 2));
        odor(smelly, 0);
        int normal = goals(slime);
        ScentReactions.react(slime, List.of(smelly));
        h.assertTrue(slime.getDeltaMovement().x > 0.25, "Slime steers away despite its custom jump controller");
        slime.setNoAi(true);
        ScentReactions.react(slime, List.of(smelly));
        h.assertTrue(goals(slime) == normal, "Disabling slime AI releases the temporary goal");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "scent_villager", timeoutTicks = 180)
    public static void villagersComplainWithoutFleeing(GameTestHelper h) {
        int[] complaints = {0};
        var villager = new Villager(EntityType.VILLAGER, h.getLevel()) {
            @Override
            public void playSound(SoundEvent sound, float volume, float pitch) {
                if (sound == SoundEvents.VILLAGER_NO) {
                    complaints[0]++;
                }
            }
        };
        Vec3 position = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 1, 2)));
        villager.setPos(position.x, position.y, position.z);
        Player smelly = player(h, new BlockPos(3, 1, 2));
        odor(smelly, 2);
        int normal = goals(villager);
        var previous = villager.getNavigation().getPath();
        ScentReactions.react(villager, List.of(smelly));
        ScentReactions.react(villager, List.of(smelly));
        h.assertTrue(complaints[0] == 1, "The villager complains only once during the cooldown");
        h.assertTrue(goals(villager) == normal, "A villager keeps its usual goals");
        h.assertTrue(villager.getNavigation().getPath() == previous, "Odor does not redirect a villager");
        h.runAfterDelay(141, () -> {
            ScentReactions.react(villager, List.of(smelly));
            h.assertTrue(complaints[0] == 2, "The villager can complain again after the cooldown");
            h.succeed();
        });
    }
}
