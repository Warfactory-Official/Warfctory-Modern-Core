package com.norwood.wfcore.rack.client;

import java.util.Locale;
import java.util.function.BiConsumer;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import com.gregtechceu.gtceu.api.GTValues;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.rack.RackAim;
import com.norwood.wfcore.rack.RackCard;
import com.norwood.wfcore.rack.RackShelfEntity;
import com.norwood.wfcore.rack.ServerRackMachine;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.gltf.NodeTable;
import com.wf.gemrender.texture.Paint;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.texture.VariantUv;
import com.wf.wflib.ui.api.WorldScreens;

/** Shelves, cards, fans, lights and display; the cabinet is a Flywheel visual. Model space as tools/server_rack_model.py. */
public class ServerRackRenderer implements BlockEntityRenderer<ServerRackMachine> {

    public static final MachineModel CABINET = new MachineModel(WFCore.id("model/server_rack.glb"));
    private static final MachineModel SHELVES = new MachineModel(WFCore.id("model/server_rack_shelves.glb"));
    private static final MachineModel CARDS = new MachineModel(WFCore.id("model/server_rack_cards.glb"));

    private static final int VIEW_DISTANCE = 128;
    private static final double LIGHTS_RANGE = 32;
    private static final float PX = 1 / 16F, LEFT = 1.5F, TOP = 1, FRONT = -0.5F, PROUD = 0.004F;
    private static final float FLOOR = 2, ROTOR_ON_CARD = 3.6F, ROTOR_ON_TOP = 0.6F, CARD_BACK = 29;
    private static final int LAMPS = 4;
    private static final int COMPUTE = 0xFF5AF58C, MEMORY = 0xFF5ABEFF, COOLING = 0xFFC8D2D8;
    private static final int DISPLAY_FPS = 5;

    public ServerRackRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ServerRackMachine rack, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (!rack.isFormed()) {
            return;
        }
        rack.motion.advance(rack, rack.getLevel().getGameTime() + partialTick);
        Direction front = rack.getFrontFacing();
        int lit = LevelRenderer.getLightColor(rack.getLevel(), rack.getBlockPos().relative(front));
        int above = LevelRenderer.getLightColor(rack.getLevel(), rack.getBlockPos().above());
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        Matrix4f origin = pose.last().pose();
        drawShelves(rack, origin, Math.max(lit, above));
        int slots = RackAim.SLOTS;
        for (int k = 0; k < RackAim.SHELVES; k++) {
            if (rack.motion.slide[k] > 0) {
                for (int i = 0; i < slots; i++) {
                    drawCard(rack, origin, k, i, lit);
                }
            }
        }
        double distance = origin.getTranslation(new org.joml.Vector3f()).length();
        if (distance < LIGHTS_RANGE) {
            drawLamps(rack, origin, buffers.getBuffer(RenderType.debugQuads()));
        }
        pose.translate(0, TOP - 6.5F * PX, FRONT - PROUD);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        WorldScreens.draw(pose, buffers, rack, RackDisplay.LAYOUT, subject -> subject == RackDisplay.RACK ? rack : null,
                44 * PX, 9 * PX, RackDisplay.WIDTH, DISPLAY_FPS);
        pose.popPose();
    }

    /** {@code m} = where shelf {@code k} stands, from its place when shut. */
    private static Matrix4f shelf(ServerRackMachine rack, int k, Matrix4f m) {
        float hinge = TOP - (RackAim.SHELF_TOP + RackAim.SHELF_PITCH * k + RackAim.SHELF_HEIGHT) * PX;
        return m.translate(0, hinge, FRONT).rotateX(-RackAim.tilt(k, rack.motion.tilt[k]))
                .translate(0, -hinge, -FRONT - rack.motion.slide[k] * PX);
    }

    private static String tier(int tier) {
        return "_" + GTValues.VN[tier].toLowerCase(Locale.ROOT);
    }

    private static void drawShelves(ServerRackMachine rack, Matrix4f origin, int light) {
        String fan = tier(rack.getTier(RackCard.Kind.FAN, 0, RackAim.SHELVES * RackAim.SLOTS));
        String[] stripes = new String[RackAim.SHELVES];
        for (int k = 0; k < stripes.length; k++) {
            stripes[k] = tier(rack.getTier(null, k * RackAim.SLOTS, (k + 1) * RackAim.SLOTS));
        }
        draw(SHELVES, origin, light, (name, m) -> {
            if (name.startsWith("shelf")) {
                shelf(rack, name.charAt(5) - '0', m);
            } else if (name.startsWith("stripe")) {
                int k = name.charAt(6) - '0';
                if (name.endsWith(stripes[k])) {
                    shelf(rack, k, m);
                } else {
                    m.zero().m33(1);
                }
            } else if (name.startsWith("rotor") && name.endsWith(fan)) {
                int i = name.charAt(5) - '0';
                m.translation(1 - i, TOP + ROTOR_ON_TOP * PX, 0).rotateY(rack.motion.fan + i);
            } else {
                m.zero().m33(1);
            }
        });
    }

    /** About its middle. */
    static void drawLoose(RackShelfEntity loose, Matrix4f pose, int light) {
        int k = loose.shelf(), tier = GTValues.LV;
        for (int i = 0; i < RackAim.SLOTS; i++) {
            tier = Math.max(tier, loose.card(i) == null ? tier : loose.card(i).tier());
        }
        String shelf = "shelf" + k, stripe = "stripe" + k, colour = tier(tier);
        Matrix4f origin = new Matrix4f(pose).translate(0,
                (RackAim.SHELF_TOP + RackAim.SHELF_PITCH * k + RackAim.SHELF_HEIGHT / 2F) * PX - TOP, -FRONT - RackAim.TRAVEL / 2F * PX);
        draw(SHELVES, origin, light, (name, m) -> {
            if (!name.equals(shelf) && !(name.startsWith(stripe) && name.endsWith(colour))) {
                m.zero().m33(1);
            }
        });
        for (int i = 0; i < RackAim.SLOTS; i++) {
            drawCard(loose.card(i), new Matrix4f(), 0, origin, k, i, light);
        }
    }

    private static void drawCard(ServerRackMachine rack, Matrix4f origin, int shelf, int slot, int light) {
        drawCard(rack.getCard(shelf * RackAim.SLOTS + slot), shelf(rack, shelf, new Matrix4f()), rack.motion.fan, origin, shelf, slot, light);
    }

    /** @param at where the shelf stands, from its place when shut */
    private static void drawCard(@Nullable RackCard card, Matrix4f at, float fan, Matrix4f origin, int shelf, int slot, int light) {
        float x = LEFT - (1 + 15 * slot) * PX;
        float y = TOP - (RackAim.SHELF_TOP + RackAim.SHELF_PITCH * shelf + RackAim.SHELF_HEIGHT - FLOOR) * PX;
        float z = FRONT + CARD_BACK * PX;
        String id = card == null ? "socket" : card.id();
        String rotor = card != null && card.kind() == RackCard.Kind.FAN ? tier(card.tier()) : "none";
        draw(card == null ? SHELVES : CARDS, origin, light, (name, m) -> {
            if (name.equals(id)) {
                m.set(at).translate(x, y, z);
            } else if (name.startsWith("rotor") && name.endsWith(rotor)) {
                m.set(at).translate(x - 7 * PX, y + ROTOR_ON_CARD * PX, z - (7 + 14 * (name.charAt(5) - '0')) * PX);
            } else {
                m.zero().m33(1);
            }
        });
    }

    private static void drawLamps(ServerRackMachine rack, Matrix4f origin, VertexConsumer out) {
        ServerRackMachine.Status status = rack.getStatus();
        if (status == ServerRackMachine.Status.OFF || status == ServerRackMachine.Status.NO_POWER) {
            return;
        }
        int busy = (int) Math.ceil(rack.getLoad() * LAMPS);
        long beat = rack.getLevel().getGameTime() / 3;
        for (int slot = 0; slot < RackAim.SHELVES * RackAim.SLOTS; slot++) {
            RackCard card = rack.getCard(slot);
            int shelf = slot / RackAim.SLOTS;
            if (card == null || shelf == rack.getOpenShelf()) {
                continue;
            }
            int colour = switch (card.kind()) {
                case CPU, AI -> COMPUTE;
                case RAM -> MEMORY;
                case FAN -> COOLING;
            };
            int y = RackAim.SHELF_TOP + RackAim.SHELF_PITCH * shelf + 1 + 2 * (slot % RackAim.SLOTS);
            Matrix4f at = shelf(rack, shelf, new Matrix4f(origin));
            lamp(out, at, 32 + LAMPS + 2, y, FRONT - PROUD, COOLING);
            for (int i = 0; i < busy; i++) {
                boolean flickers = i == busy - 1 && (beat * 31 + slot * 17L & 7) < 3;
                if (!flickers) {
                    lamp(out, at, 32 + i, y, FRONT - PROUD, colour);
                }
            }
        }
    }

    /** One pixel of the front. */
    private static void lamp(VertexConsumer out, Matrix4f origin, int x, int y, float z, int argb) {
        float x0 = LEFT - x * PX, y0 = TOP - y * PX;
        out.addVertex(origin, x0, y0, z).setColor(argb);
        out.addVertex(origin, x0 - PX, y0, z).setColor(argb);
        out.addVertex(origin, x0 - PX, y0 - PX, z).setColor(argb);
        out.addVertex(origin, x0, y0 - PX, z).setColor(argb);
    }

    private static void draw(MachineModel asset, Matrix4f pose, int light, BiConsumer<String, Matrix4f> place) {
        GemRenderGltfModel model = asset.model();
        if (model == null) {
            return;
        }
        Matrix4f[] palette = model.newPalette();
        NodeTable nodes = model.layout().nodeTable();
        for (int slot = 0; slot < palette.length; slot++) {
            place.accept(nodes.nodeName(slot), palette[slot].identity());
        }
        DirectRenderer.submitPalette(model, palette, null, new Matrix4f(pose), light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF,
                DirectPass.LEVEL, VariantUv.NONE, TextureSlots.NONE, DrawLook.BODY, Paint.NONE, model.paintReference(), null);
    }

    @Override
    public boolean shouldRenderOffScreen(ServerRackMachine rack) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(ServerRackMachine rack) {
        return rack.getRenderBounds();
    }
}
