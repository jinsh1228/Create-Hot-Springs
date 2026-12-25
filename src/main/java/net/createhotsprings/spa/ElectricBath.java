package net.createhotsprings.spa;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The current of an electric bath. How strong it feels grows with the voltage, near a plate and with metal on the body. A moderate current loosens the
 * body; one that is too strong gives a shock, and one that lasts more than three minutes leaves the bather sluggish.
 */
public final class ElectricBath {
    /** From this the current hurts: always at ten volts, and close to a plate at seven. */
    public static final double SHOCK = 9;
    /** Close to a plate the current feels this much stronger; the extra is gone a block and a half away. */
    public static final double NEAR = .4;
    /** Iron, gold or chain armour. */
    public static final double METAL = 1.25;
    /** A bath of three minutes at most. */
    public static final int LIMIT_TICKS = 3600;
    /** A minute out of the current starts the count again. */
    public static final int REST_TICKS = 1200;
    private static final int SHOCK_INTERVAL = 20;

    private ElectricBath() { }

    /** How strong {@code volts} feel {@code distance} blocks from the nearer plate. */
    public static double feel(int volts, double distance, boolean metal) {
        return volts * (1 + NEAR * Math.clamp(1.5 - distance, 0, 1)) * (metal ? METAL : 1);
    }

    /** The volts between the plates of {@code field} now: the weaker setting of the two, once the current has come on and the plates are under water. */
    public static int volts(Level level, BathFittings.Field field, double surface) {
        var first = level.getBlockState(field.first());
        var second = level.getBlockState(field.second());
        if (!(first.getBlock() instanceof ElectrodeBlock) || !(second.getBlock() instanceof ElectrodeBlock) || surface < field.first().getY() + .45
            || !first.getValue(ElectrodeBlock.LIVE) || !second.getValue(ElectrodeBlock.LIVE)) {
            return 0;
        }
        return ElectrodeBlock.volts(Math.min(first.getValue(ElectrodeBlock.STRENGTH), second.getValue(ElectrodeBlock.STRENGTH)));
    }

    private static AABB water(BathFittings.Field field) {
        return new AABB(field.first().relative(field.along())).minmax(new AABB(field.second().relative(field.along().getOpposite())));
    }

    /** The current on whoever is between the plates, for the last {@code ticks}. */
    public static void run(ServerLevel level, BathSpoutBlockEntity bath, int ticks, long now) {
        double surface = bath.shape().surface(bath.water().amount());
        for (var field : bath.fittings().fields()) {
            int volts = volts(level, field, surface);
            if (volts == 0) {
                continue;
            }
            for (var body : level.getEntitiesOfClass(LivingEntity.class, water(field))) {
                if (body.isSpectator() || bath.depth(body, surface) < BathSpoutBlockEntity.FOOT_DEPTH) {
                    continue;
                }
                double from = field.along().getAxis().choose(body.getX() - field.first().getX(), 0, body.getZ() - field.first().getZ()) - 1;
                double distance = Math.max(0, Math.min(from, field.gap() - from));
                touch(level, body, volts, distance, ticks, now);
            }
        }
    }

    static void touch(ServerLevel level, LivingEntity body, int volts, double distance, int ticks, long now) {
        if (feel(volts, distance, metal(body)) >= SHOCK) {
            if (now / SHOCK_INTERVAL != (now - ticks) / SHOCK_INTERVAL) {
                shock(level, body, volts);
            }
            return;
        }
        if (!(body instanceof Player player)) {
            return;
        }
        var state = player.getData(HSAttachments.SPA);
        if (now - state.lastElectric > REST_TICKS) {
            state.electricTicks = 0;
        }
        int before = state.electricTicks;
        state.electricTicks += ticks;
        state.lastElectric = now;
        HSAdvancements.grant(player, HSAdvancements.ELECTRIC_BATH);
        if (state.electricTicks <= LIMIT_TICKS) {
            SpaState.knead(player, volts >= 5 ? 1 : 0, ticks);
            return;
        }
        player.removeEffect(HSMobEffects.LIGHTNESS);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, REST_TICKS, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, REST_TICKS, 0));
        if (before <= LIMIT_TICKS) {
            player.displayClientMessage(Component.translatable("japanese_hot_springs.electric.too_long"), true);
        }
    }

    private static void shock(ServerLevel level, LivingEntity body, int volts) {
        var source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HSMobEffects.ELECTRIC_SHOCK));
        if (!body.hurt(source, volts >= 10 ? 2 : 1)) {
            return;
        }
        body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, body.getX(), body.getY() + body.getBbHeight() * .5, body.getZ(), 18, .3, .4, .3, .6);
        level.playSound(null, body.blockPosition(), HSSounds.BATH_SHOCK.get(), SoundSource.BLOCKS, .7f, 1);
        if (body instanceof Player player) {
            player.displayClientMessage(Component.translatable("japanese_hot_springs.electric.shocked"), true);
            HSAdvancements.grant(player, HSAdvancements.ELECTRIC_SHOCK);
        }
    }

    private static boolean metal(LivingEntity body) {
        for (var slot : EquipmentSlot.values()) {
            if (slot.isArmor() && body.getItemBySlot(slot).getItem() instanceof ArmorItem armor
                && (armor.getMaterial().is(ArmorMaterials.IRON) || armor.getMaterial().is(ArmorMaterials.GOLD) || armor.getMaterial().is(ArmorMaterials.CHAIN))) {
                return true;
            }
        }
        return false;
    }

    /** Now and then a faint spark in the water between live plates, more of them the stronger the current. Called every four ticks on clients. */
    public static void sparkle(Level level, BathSpoutBlockEntity bath, double surface) {
        for (var field : bath.fittings().fields()) {
            int volts = volts(level, field, surface);
            if (volts == 0 || ChannelEffects.distanceSquared.applyAsDouble(field.first()) > 400) {
                continue;
            }
            var random = level.random;
            // In cloudy water they are not to be seen.
            if (random.nextInt(60) < volts && random.nextInt(77) < 255 - (BathWaterColor.of(bath.water()) >>> 24)) {
                var plate = random.nextBoolean() ? field.first() : field.second();
                var into = plate.equals(field.first()) ? field.along() : field.along().getOpposite();
                double side = random.nextDouble() * .7 - .35;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, plate.getX() + .5 + into.getStepX() * .56 + into.getStepZ() * side,
                    plate.getY() + .3 + random.nextDouble() * .4, plate.getZ() + .5 + into.getStepZ() * .56 + into.getStepX() * side,
                    into.getStepX() * .4, .05, into.getStepZ() * .4);
            }
            if (level.getGameTime() % 40 < 4) {
                hum(level, field.first(), volts);
            }
        }
    }

    private static void hum(Level level, BlockPos plate, int volts) {
        level.playLocalSound(plate.getX() + .5, plate.getY() + .5, plate.getZ() + .5, HSSounds.BATH_HUM.get(), SoundSource.BLOCKS, .05f + volts * .015f, 1, false);
    }
}
