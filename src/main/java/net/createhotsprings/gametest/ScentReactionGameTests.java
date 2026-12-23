package net.createhotsprings.gametest;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.effect.Hygiene;
import net.createhotsprings.effect.OdorExposure;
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
        player.addEffect(new MobEffectInstance(HSMobEffects.BODY_ODOR, MobEffectInstance.INFINITE_DURATION, amplifier));
    }

    private static void distance(Player player, Mob mob, double blocks) {
        player.setPos(mob.getX() + blocks, mob.getY(), mob.getZ());
    }

    // Mock players are not registered in the level. Drive the same level-tick logic with them.
    @GameTest(template = "empty", batch = "scent_ranges", timeoutTicks = 650)
    public static void odorAmplifiersExtendTheRange(GameTestHelper h) {
        var cow = h.spawn(EntityType.COW, new BlockPos(1, 1, 2));
        cow.setNoAi(true);
        Player smelly = player(h, new BlockPos(2, 1, 2));
        OdorExposure exposure = new OdorExposure();
        float health = cow.getHealth();
        for (int tick = 1; tick <= 600; tick++) {
            int step = tick;
            h.runAfterDelay(tick, () -> {
                int stage = (step - 1) / 200;
                int withinStage = (step - 1) % 200 + 1;
                int range = 2 + 2 * stage;
                if (withinStage == 1) {
                    odor(smelly, stage);
                }
                distance(smelly, cow, withinStage <= 100 ? range + 0.125 : range);
                exposure.tick(h.getLevel(), List.of(smelly));
                float expected = health - stage - (withinStage == 200 ? 1 : 0);
                h.assertTrue(cow.getHealth() == expected, "Odor damages only after 100 ticks within range " + range);
                if (step == 600) {
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty", batch = "scent_damage", timeoutTicks = 260)
    public static void odorDamagesAt100TicksThenEvery20WithoutStacking(GameTestHelper h) {
        var cow = h.spawn(EntityType.COW, new BlockPos(6, 1, 2));
        cow.setNoAi(true);
        var husk = h.spawn(EntityType.HUSK, new BlockPos(7, 1, 2));
        husk.setNoAi(true);
        Player first = player(h, new BlockPos(4, 1, 2));
        Player second = player(h, new BlockPos(8, 1, 2));
        odor(first, 0);
        odor(second, 2);
        OdorExposure exposure = new OdorExposure();
        float health = cow.getHealth();
        float hostileHealth = husk.getHealth();
        for (int tick = 1; tick <= 241; tick++) {
            int step = tick;
            h.runAfterDelay(tick, () -> {
                // Switching between overlapping sources must preserve one continuous timer.
                if (step == 75) {
                    first.removeEffect(HSMobEffects.BODY_ODOR);
                } else if (step == 141) {
                    second.removeEffect(HSMobEffects.BODY_ODOR);
                } else if (step == 142) {
                    odor(second, 2);
                }
                exposure.tick(h.getLevel(), List.of(first, second));
                exposure.tick(h.getLevel(), List.of(first, second));
                float expected = health;
                if (step >= 100) {
                    expected -= 1 + (Math.min(step, 140) - 100) / 20;
                }
                if (step == 241) {
                    expected--;
                }
                h.assertTrue(cow.getHealth() == expected, "Damage schedule at exposure tick " + step);
                h.assertTrue(husk.getHealth() == hostileHealth - (health - expected),
                    "Hostile mobs follow the same damage schedule");
                if (step == 241) {
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty", batch = "scent_dragon", timeoutTicks = 130)
    public static void dragonAlsoTakesGenericDamage(GameTestHelper h) {
        var dragon = h.spawn(EntityType.ENDER_DRAGON, new BlockPos(7, 2, 2));
        dragon.setNoAi(true);
        Player smelly = player(h, new BlockPos(5, 2, 2));
        odor(smelly, 0);
        OdorExposure exposure = new OdorExposure();
        float health = dragon.getHealth();
        for (int tick = 1; tick <= 120; tick++) {
            int step = tick;
            h.runAfterDelay(tick, () -> {
                exposure.tick(h.getLevel(), List.of(smelly));
                float expected = health - (step < 100 ? 0 : 1 + (step - 100) / 20);
                h.assertTrue(dragon.getHealth() == expected, "Dragon damage schedule at tick " + step);
                if (step == 120) {
                    dragon.discard();
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty", batch = "scent_reset", timeoutTicks = 330)
    public static void leavingAndWashingResetExposure(GameTestHelper h) {
        var cow = h.spawn(EntityType.COW, new BlockPos(6, 1, 2));
        cow.setNoAi(true);
        Player smelly = player(h, new BlockPos(4, 1, 2));
        odor(smelly, 0);
        OdorExposure exposure = new OdorExposure();
        float health = cow.getHealth();
        for (int tick = 1; tick <= 300; tick++) {
            int step = tick;
            h.runAfterDelay(tick, () -> {
                if (step == 100) {
                    distance(smelly, cow, 7);
                } else if (step == 101) {
                    distance(smelly, cow, 2);
                } else if (step == 200) {
                    for (int soak = 10; soak <= 100; soak += 10) {
                        Hygiene.bathe(smelly, soak, 10, false);
                    }
                    h.assertTrue(!smelly.hasEffect(HSMobEffects.BODY_ODOR), "Bathing washes off odor");
                } else if (step == 201) {
                    odor(smelly, 0);
                }
                exposure.tick(h.getLevel(), List.of(smelly));
                h.assertTrue(cow.getHealth() == health - (step == 300 ? 1 : 0),
                    "Leaving or washing resets all exposure at tick " + step);
                if (step == 300) {
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty", batch = "scent_hostile")
    public static void odorDoesNotRedirectHostileMobs(GameTestHelper h) {
        var zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(7, 1, 2));
        Player smelly = player(h, new BlockPos(5, 1, 2));
        Player fragrance = player(h, new BlockPos(8, 1, 2));
        odor(smelly, 2);
        fragrance.addEffect(new MobEffectInstance(HSMobEffects.FRAGRANCE, 200));
        var slime = h.spawn(EntityType.SLIME, new BlockPos(9, 1, 2));
        var shulker = h.spawn(EntityType.SHULKER, new BlockPos(11, 1, 2));
        zombie.setTarget(smelly);
        int normal = goals(zombie);
        int slimeGoals = goals(slime);
        var previous = zombie.getNavigation().getPath();
        Vec3 motion = slime.getDeltaMovement();
        Vec3 position = shulker.position();

        new OdorExposure().tick(h.getLevel(), List.of(smelly, fragrance));
        ScentReactions.react(zombie, List.of(smelly, fragrance));
        ScentReactions.react(slime, List.of(smelly));
        ScentReactions.react(shulker, List.of(smelly));

        h.assertTrue(goals(zombie) == normal, "Hostile mobs keep their normal goals");
        h.assertTrue(zombie.getTarget() == smelly, "Odor does not clear the hostile target");
        h.assertTrue(zombie.getNavigation().getPath() == previous, "Odor does not replace navigation");
        h.assertTrue(goals(slime) == slimeGoals && slime.getDeltaMovement().equals(motion), "Odor does not steer slimes");
        h.assertTrue(shulker.position().equals(position), "Odor does not teleport shulkers");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "scent_fragrance")
    public static void fragranceLeavesVillagersAlone(GameTestHelper h) {
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(4, 1, 2));
        Player scented = player(h, new BlockPos(10, 1, 2));
        scented.addEffect(new MobEffectInstance(HSMobEffects.FRAGRANCE, 200));
        int normal = goals(villager);
        var path = villager.getNavigation().getPath();
        ScentReactions.react(villager, List.of(scented));
        h.assertTrue(goals(villager) == normal && villager.getNavigation().getPath() == path,
            "Fragrance leaves villager goals and navigation unchanged");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "scent_fragrance")
    public static void fragranceStillAttractsPassiveMobs(GameTestHelper h) {
        var cow = h.spawn(EntityType.COW, new BlockPos(6, 2, 2));
        Player fragrance = player(h, new BlockPos(12, 2, 2));
        Player smelly = player(h, new BlockPos(11, 2, 2));
        fragrance.addEffect(new MobEffectInstance(HSMobEffects.FRAGRANCE, 200));
        odor(smelly, 0);
        cow.setOnGround(true);
        h.runAfterDelay(5, () -> {
            h.assertTrue(cow.onGround(), "The cow stands on the test floor");
            int normal = goals(cow);
            distance(fragrance, cow, 11);
            ScentReactions.react(cow, List.of(fragrance, smelly));
            h.assertTrue(goals(cow) == normal, "Fragrance cannot reach eleven blocks");
            distance(fragrance, cow, 6);
            ScentReactions.react(cow, List.of(fragrance, smelly));
            var path = cow.getNavigation().getPath();
            h.assertTrue(path != null && path.getEndNode() != null, "Fragrance provides an approach path");
            h.assertTrue(path.getEndNode().x + 0.5 > cow.getX(), "The cow approaches the fragrant player");
            double startX = cow.getX();
            for (int tick = 1; tick <= 15; tick++) {
                h.runAfterDelay(tick, () -> ScentReactions.react(cow, List.of(fragrance, smelly)));
            }
            h.runAfterDelay(16, () -> {
                h.assertTrue(cow.getX() > startX + 0.5, "The cow actually approaches the fragrance");
                cow.setNoAi(true);
                ScentReactions.react(cow, List.of(fragrance, smelly));
                h.assertTrue(goals(cow) == normal, "Disabled AI releases the fragrance goal");
                h.assertTrue(cow.getNavigation().getPath() == null, "The fragrance path is released");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "scent_villager", timeoutTicks = 180)
    public static void villagersComplainAndTakeDamageWithoutFleeing(GameTestHelper h) {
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
        villager.setNoAi(true);
        h.getLevel().addFreshEntity(villager);
        Player smelly = player(h, new BlockPos(3, 1, 2));
        odor(smelly, 2);
        int normal = goals(villager);
        float health = villager.getHealth();
        OdorExposure exposure = new OdorExposure();
        for (int tick = 1; tick <= 142; tick++) {
            int step = tick;
            h.runAfterDelay(tick, () -> {
                exposure.tick(h.getLevel(), List.of(smelly));
                h.assertTrue(goals(villager) == normal, "A villager keeps its usual goals");
                h.assertTrue(villager.getNavigation().getPath() == null, "Odor does not redirect a villager");
                if (step <= 100) {
                    h.assertTrue(complaints[0] == 1, "The villager complains only once during cooldown");
                }
                if (step >= 99 && step <= 100) {
                    h.assertTrue(villager.getHealth() == health - (step == 100 ? 1 : 0),
                        "Villagers also take damage on the 100th tick");
                }
                if (step == 142) {
                    h.assertTrue(complaints[0] == 2, "The villager can complain again after the cooldown");
                    h.assertTrue(villager.getHealth() == health - 3, "Villagers receive repeated damage");
                    h.succeed();
                }
            });
        }
    }
}
