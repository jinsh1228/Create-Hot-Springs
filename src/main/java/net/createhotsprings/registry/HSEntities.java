package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.sauna.SeatEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSEntities {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, CreateHotSprings.MOD_ID);

    /** The invisible seat of a rest chair. */
    public static final Supplier<EntityType<SeatEntity>> SEAT = TYPES.register("seat",
        () -> EntityType.Builder.<SeatEntity>of(SeatEntity::new, MobCategory.MISC).sized(.1f, .1f).noSave().noSummon().build("seat"));

    private HSEntities() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
