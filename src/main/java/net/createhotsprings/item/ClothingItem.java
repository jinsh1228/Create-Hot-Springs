package net.createhotsprings.item;

import java.util.EnumMap;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The yukata, worn in the chest slot, and the geta, worn on the feet. They are clothing only: they guard against nothing and never wear out. */
public class ClothingItem extends ArmorItem {
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, CreateHotSprings.MOD_ID);
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> CLOTHING = MATERIALS.register("clothing", id -> new ArmorMaterial(
        Util.make(new EnumMap<>(ArmorItem.Type.class), defense -> { }), 0, SoundEvents.ARMOR_EQUIP_LEATHER,
        () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(id)), 0, 0));

    /** The yukata of every pattern of cloth, by the name of the item. */
    public static final List<String> YUKATA = List.of("striped_yukata", "indigo_yukata", "sakura_yukata", "matsuba_yukata");

    private final ResourceLocation texture;

    public ClothingItem(String name, ArmorItem.Type type, Properties properties) {
        super(CLOTHING, type, properties);
        texture = CreateHotSprings.id("textures/entity/clothing/" + name + ".png");
    }

    public static void register(IEventBus bus) {
        MATERIALS.register(bus);
    }

    /** None, so that the tooltip does not list a protection of zero. */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return ItemAttributeModifiers.EMPTY;
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean innerModel) {
        return texture;
    }
}
