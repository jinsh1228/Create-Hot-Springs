package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Wetness;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The wet look of a bather: skin, hair and clothes turn darker, they gleam, and now and then a drop runs down or falls. */
final class WetBody extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final int FRAMES = 16;
    private static final int FRAME_TICKS = 4;
    private static final ResourceLocation[][] GLEAM = {frames("wet_body_wide_"), frames("wet_body_slim_")};
    /** What the darker film over the skin leaves of its colour, and how thick it is on a dripping body. */
    private static final int DARK = 0x6E7C92;
    private static final float DARKNESS = .46f;
    private static final int NEAR = 24;
    /** The arm of the first person is being drawn by this class. */
    private static boolean drawing;

    private WetBody(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private static ResourceLocation[] frames(String name) {
        var found = new ResourceLocation[FRAMES];
        for (int i = 0; i < FRAMES; i++) {
            found[i] = CreateHotSprings.id("textures/entity/wet_body/" + name + i + ".png");
        }
        return found;
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener(WetBody::layers);
        NeoForge.EVENT_BUS.addListener(WetBody::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, WetBody::firstPerson);
    }

    private static void layers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new WetBody(renderer));
            }
        }
    }

    private static ResourceLocation gleam(AbstractClientPlayer player) {
        int frame = (int) Math.floorMod(player.tickCount / FRAME_TICKS + player.getId() * 5L, FRAMES);
        return GLEAM[player.getSkin().model() == PlayerSkin.Model.SLIM ? 1 : 0][frame];
    }

    private static int dark(float wet) {
        return FastColor.ARGB32.color(Math.round(255 * DARKNESS * Mth.sqrt(wet)), DARK);
    }

    private static int bright(float wet) {
        return FastColor.ARGB32.color(Math.round(255 * Mth.clamp(wet * 1.1f, 0, 1)), 0xFFFFFF);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partial, float age, float headYaw, float headPitch) {
        float wet = Wetness.of(player);
        if (wet == 0 || player.isInvisible()) {
            return;
        }
        // The film is the skin once more, so it lies wherever that has colour, also on hair and jackets.
        getParentModel().renderToBuffer(stack, buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture())), light,
            OverlayTexture.NO_OVERLAY, dark(wet));
        getParentModel().renderToBuffer(stack, buffers.getBuffer(RenderType.entityTranslucent(gleam(player))), light, OverlayTexture.NO_OVERLAY,
            bright(wet));
    }

    /** The arm of the first person has no layers: it is drawn here and wetted after it. */
    private static void firstPerson(RenderArmEvent event) {
        var player = event.getPlayer();
        float wet = drawing || event.isCanceled() ? 0 : Wetness.of(player);
        if (wet == 0 || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        event.setCanceled(true);
        var stack = event.getPoseStack();
        var buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        drawing = true;
        try {
            if (right) {
                renderer.renderRightHand(stack, buffers, light, player);
            } else {
                renderer.renderLeftHand(stack, buffers, light, player);
            }
        } finally {
            drawing = false;
        }
        arm(renderer.getModel(), right, stack, buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture())), light, dark(wet));
        arm(renderer.getModel(), right, stack, buffers.getBuffer(RenderType.entityTranslucent(gleam(player))), light, bright(wet));
    }

    private static void arm(PlayerModel<AbstractClientPlayer> model, boolean right, PoseStack stack, VertexConsumer out, int light, int color) {
        (right ? model.rightArm : model.leftArm).render(stack, out, light, OverlayTexture.NO_OVERLAY, color);
        (right ? model.rightSleeve : model.leftSleeve).render(stack, out, light, OverlayTexture.NO_OVERLAY, color);
    }

    /** Drops fall off hands and hems, ever fewer as the body dries. */
    private static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        var random = mc.level.random;
        for (var player : mc.level.players()) {
            float wet = Wetness.of(player);
            if (wet == 0 || random.nextFloat() > .07f * wet * wet || player.isInvisible() || player.isInWater() || player.isSpectator()
                    || player.distanceToSqr(eye) > NEAR * NEAR || player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                continue;
            }
            double angle = random.nextDouble() * Math.PI * 2;
            double height = player.getBbHeight() * (.22 + .5 * random.nextDouble());
            double out = player.getBbWidth() * (.42 + .1 * random.nextDouble());
            mc.level.addParticle(ChannelEffects.DEW.get(), player.getX() + Math.cos(angle) * out, player.getY() + height,
                player.getZ() + Math.sin(angle) * out, height, DewDrop.BODY, 3);
        }
    }
}
