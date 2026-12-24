package net.createhotsprings.client;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * The geta on the feet: a board on two teeth, and the thong over the foot. The wearer is not lifted, so the lowest two pixels of the leg are
 * hidden in the board and in a dark box between the teeth. The texture is laid out in {@code art/geta/generate.py}.
 */
final class GetaModel extends HumanoidModel<LivingEntity> {
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(CreateHotSprings.id("geta"), "main");
    private static GetaModel model;

    private GetaModel(ModelPart root) {
        super(root);
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> event.registerLayerDefinition(LAYER, GetaModel::layer));
        modEventBus.addListener(GetaModel::extensions);
    }

    private static LayerDefinition layer() {
        var mesh = createMesh(CubeDeformation.NONE, 0);
        var root = mesh.getRoot();
        root.addOrReplaceChild("right_leg", foot(false), PartPose.offset(-1.9f, 12, 0));
        root.addOrReplaceChild("left_leg", foot(true), PartPose.offset(1.9f, 12, 0));
        return LayerDefinition.create(mesh, 32, 32);
    }

    private static CubeListBuilder foot(boolean left) {
        // Narrower towards the other foot, for the legs stand closer together than the boards are wide.
        float side = left ? .15f : -.15f;
        var wide = new CubeDeformation(.2f, 0, .25f);
        return CubeListBuilder.create().mirror(left)
            .texOffs(0, 0).addBox(-2 + side, 10, -3.25f, 4, 1, 6, wide)
            .texOffs(0, 7).addBox(-2 + side, 11, -2.5f, 4, 1, 1, new CubeDeformation(.2f, 0, .1f))
            .texOffs(10, 7).addBox(-2 + side, 11, 1.5f, 4, 1, 1, new CubeDeformation(.2f, 0, .1f))
            .texOffs(0, 9).addBox(-2, 11, -2, 4, 1, 4, new CubeDeformation(.05f, -.01f, .05f))
            .texOffs(0, 16).addBox(-2, 8, -2, 4, 2, 4, new CubeDeformation(.32f, 0, .32f));
    }

    private static void extensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (model == null) {
                    model = new GetaModel(Minecraft.getInstance().getEntityModels().bakeLayer(LAYER));
                }
                return model;
            }
        }, HSItems.GETA.get());
    }
}
