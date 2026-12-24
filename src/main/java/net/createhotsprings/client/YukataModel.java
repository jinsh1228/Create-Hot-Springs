package net.createhotsprings.client;

import java.util.List;

import com.google.common.collect.Iterables;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * The yukata on a body: a robe with an obi, sleeves with a pouch, and a skirt of a front and a back half. The front half swings with the leg
 * that is ahead and the back half with the one behind, so the hem opens at a stride without showing the legs. The texture is laid out in
 * {@code art/yukata/generate.py}.
 */
final class YukataModel extends HumanoidModel<LivingEntity> {
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(CreateHotSprings.id("yukata"), "main");
    /** Over the second layer of a skin (.25) and leggings (.5). */
    private static final float CLOTH = .6f;
    private static YukataModel model;

    private final ModelPart front;
    private final ModelPart back;

    private YukataModel(ModelPart root) {
        super(root);
        front = root.getChild("front");
        back = root.getChild("back");
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> event.registerLayerDefinition(LAYER, YukataModel::layer));
        modEventBus.addListener(YukataModel::extensions);
    }

    private static LayerDefinition layer() {
        var mesh = createMesh(CubeDeformation.NONE, 0);
        var root = mesh.getRoot();
        var cloth = new CubeDeformation(CLOTH);
        root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4, 0, -2, 8, 12, 4, cloth)
            .texOffs(24, 0).addBox(-4, 8, -2, 8, 3, 4, new CubeDeformation(.85f, 0, .85f))
            .texOffs(48, 0).addBox(-2.5f, 8, 2.5f, 5, 3, 2), PartPose.ZERO);
        // The pouch hangs from the back of the sleeve and continues its sides.
        var pouch = new CubeDeformation(CLOTH, CLOTH, 0);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create()
            .texOffs(0, 16).addBox(-3, -2, -2, 4, 9, 4, cloth)
            .texOffs(16, 16).addBox(-3, 2, CLOTH + 2, 4, 5, 2, pouch), PartPose.offset(-5, 2, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror()
            .texOffs(0, 16).addBox(-1, -2, -2, 4, 9, 4, cloth)
            .texOffs(16, 16).addBox(-1, 2, CLOTH + 2, 4, 5, 2, pouch), PartPose.offset(5, 2, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
            .texOffs(0, 32).addBox(-2, 0, -2, 4, 9, 4, new CubeDeformation(.55f, 0, .55f)), PartPose.offset(-1.9f, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror()
            .texOffs(0, 32).addBox(-2, 0, -2, 4, 9, 4, new CubeDeformation(.55f, 0, .55f)), PartPose.offset(1.9f, 12, 0));
        // Two halves that meet in the middle and reach a little further out than the legs in them.
        var half = new CubeDeformation(.65f, .1f, .325f);
        root.addOrReplaceChild("front", CubeListBuilder.create()
            .texOffs(16, 32).addBox(-4, 0, -2.325f, 8, 9, 2, half), PartPose.offset(0, 12, 0));
        root.addOrReplaceChild("back", CubeListBuilder.create()
            .texOffs(36, 32).addBox(-4, 0, .325f, 8, 9, 2, half), PartPose.offset(0, 12, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void extensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (model == null) {
                    model = new YukataModel(Minecraft.getInstance().getEntityModels().bakeLayer(LAYER));
                }
                return model;
            }

            @Override
            public void setupModelAnimations(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, Model worn, float limbSwing, float limbSwingAmount,
                    float partialTick, float ageInTicks, float headYaw, float headPitch) {
                if (worn == model) {
                    model.drape();
                }
            }
        }, HSItems.YUKATA.values().stream().map(item -> (Item) item.get()).toArray(Item[]::new));
    }

    /** Hangs the skirt from the hips, once the pose of the wearer has been copied. */
    private void drape() {
        rightLeg.visible = true;
        leftLeg.visible = true;
        for (var half : List.of(front, back)) {
            half.setPos((rightLeg.x + leftLeg.x) / 2, (rightLeg.y + leftLeg.y) / 2, (rightLeg.z + leftLeg.z) / 2);
            half.yRot = (rightLeg.yRot + leftLeg.yRot) / 2;
            half.zRot = (rightLeg.zRot + leftLeg.zRot) / 2;
        }
        front.xRot = Math.min(rightLeg.xRot, leftLeg.xRot);
        back.xRot = Math.max(rightLeg.xRot, leftLeg.xRot);
    }

    @Override
    protected Iterable<ModelPart> bodyParts() {
        return Iterables.concat(super.bodyParts(), List.of(front, back));
    }
}
