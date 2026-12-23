package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.effect.BathEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What baths leave on bathers (DESIGN.md 9), and the damage of water too hot to bathe in. */
public final class HSMobEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, CreateHotSprings.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> HAPPINESS = EFFECTS.register("happiness",
        net.createhotsprings.effect.HappinessEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> AFTERGLOW = EFFECTS.register("afterglow",
        () -> new BathEffect(BathEffect.Kind.AFTERGLOW, MobEffectCategory.BENEFICIAL, 0xF2B06B));
    public static final DeferredHolder<MobEffect, MobEffect> WARMTH = EFFECTS.register("warmth",
        () -> net.createhotsprings.compat.ColdSweat.protect(new BathEffect(BathEffect.Kind.WARMTH, MobEffectCategory.BENEFICIAL, 0xE86A3A)));
    public static final DeferredHolder<MobEffect, MobEffect> REFRESHED = EFFECTS.register("refreshed",
        () -> new BathEffect(BathEffect.Kind.REFRESHED, MobEffectCategory.BENEFICIAL, 0x7CD6E0));
    public static final DeferredHolder<MobEffect, MobEffect> OVERHEATED = EFFECTS.register("overheated",
        () -> new BathEffect(BathEffect.Kind.OVERHEATED, MobEffectCategory.HARMFUL, 0xD84A6A));

    /** Lightness, from drinking water of the metabolism spring types: a little faster on foot. */
    public static final DeferredHolder<MobEffect, MobEffect> LIGHTNESS = EFFECTS.register("lightness",
        () -> new BathEffect(BathEffect.Kind.LIGHTNESS, MobEffectCategory.BENEFICIAL, 0xB8E07A)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, CreateHotSprings.id("effect.lightness"), 0.1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** Water at 44 °C and more (data/japanese_hot_springs/damage_type/scald.json). */
    public static final ResourceKey<DamageType> SCALD = ResourceKey.create(Registries.DAMAGE_TYPE, CreateHotSprings.id("scald"));

    public static final DeferredHolder<MobEffect, MobEffect> BODY_ODOR = EFFECTS.register("body_odor",
        () -> new MobEffect(MobEffectCategory.HARMFUL, 0x889237) { });
    public static final DeferredHolder<MobEffect, MobEffect> FRAGRANCE = EFFECTS.register("fragrance",
        () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x82D49B) { });
    public static final DeferredHolder<MobEffect, MobEffect> MUDDY = EFFECTS.register("muddy",
        () -> new MobEffect(MobEffectCategory.NEUTRAL, 0x795743) {
            @Override
            public void fillEffectCures(java.util.Set<net.neoforged.neoforge.common.EffectCure> cures,
                    net.minecraft.world.effect.MobEffectInstance instance) { }
        });
    public static final DeferredHolder<MobEffect, MobEffect> BEAUTY = EFFECTS.register("beauty",
        () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFAFBA) { });

    /** ととのい, from a sauna, a cold bath and a rest outdoors (see {@code Totonou}): a slow healing and a little speed. */
    public static final DeferredHolder<MobEffect, MobEffect> TOTONOU = EFFECTS.register("totonou",
        () -> new net.createhotsprings.effect.TotonouEffect().addAttributeModifier(Attributes.MOVEMENT_SPEED, CreateHotSprings.id("effect.totonou"), 0.1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** The body wet from a bath; a towel wipes it away, and if it dries on its own the bather may catch a cold. */
    public static final DeferredHolder<MobEffect, MobEffect> WET = EFFECTS.register("wet",
        () -> new MobEffect(MobEffectCategory.NEUTRAL, 0x60AAE0) { });
    /** A cold from cooling down wet; bathing with it only makes it worse. */
    public static final DeferredHolder<MobEffect, MobEffect> CHILL = EFFECTS.register("chill",
        () -> new net.createhotsprings.effect.ChillEffect().addAttributeModifier(Attributes.MOVEMENT_SPEED, CreateHotSprings.id("effect.chill"), -0.1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** The body loosened by the jets of a jet bath or the current of an electric bath: digging and swinging come a little easier. */
    public static final DeferredHolder<MobEffect, MobEffect> LOOSENED = EFFECTS.register("loosened",
        () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x8FD0C4) { }
            .addAttributeModifier(Attributes.BLOCK_BREAK_SPEED, CreateHotSprings.id("effect.loosened"), 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_SPEED, CreateHotSprings.id("effect.loosened"), 0.05, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** Cold mineral water or cider in the body, given only with Cold Sweat: it holds off that mod's heat as Warmth holds off its cold. */
    public static final DeferredHolder<MobEffect, MobEffect> COOLED = EFFECTS.register("cooled",
        () -> net.createhotsprings.compat.ColdSweat.cool(new MobEffect(MobEffectCategory.BENEFICIAL, 0x9ADCF2) { }));
    /** 爽快, from a cider after a bath (see {@code CiderItem}): light feet, quick hands and a clear head. */
    public static final DeferredHolder<MobEffect, MobEffect> INVIGORATED = EFFECTS.register("invigorated",
        () -> new net.createhotsprings.effect.InvigoratedEffect()
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, CreateHotSprings.id("effect.invigorated"), 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.BLOCK_BREAK_SPEED, CreateHotSprings.id("effect.invigorated"), 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** The current of an electric bath set too strong (data/japanese_hot_springs/damage_type/electric_shock.json). */
    public static final ResourceKey<DamageType> ELECTRIC_SHOCK = ResourceKey.create(Registries.DAMAGE_TYPE, CreateHotSprings.id("electric_shock"));

    private HSMobEffects() { }

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
    }
}
