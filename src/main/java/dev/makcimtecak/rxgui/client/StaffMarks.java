package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A small label above players the moderator should notice: reports waiting in the team queue (RxReport data the
 * mod already receives) and the player under their own check. Depth-tested like a nametag, never through walls.
 */
final class StaffMarks {
    private static final double RANGE = 48;
    private record Mark(String text, int color) { }

    private StaffMarks() { }

    static void register() { WorldRenderEvents.AFTER_ENTITIES.register(StaffMarks::render); }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null || client.options.hudHidden
                || !StaffRuntime.allowed() || !StaffConfig.get().playerMarksEnabled) return;
        Map<String, Mark> marks = marks();
        if (marks.isEmpty()) return;
        Vec3d camera = context.camera().getPos();
        float delta = context.tickCounter().getTickDelta(true);
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider.Immediate consumers = client.getBufferBuilders().getEntityVertexConsumers();
        TextRenderer font = client.textRenderer;
        // Darker than a nametag backdrop so coloured text stays readable against the sky.
        int background = 0x8C000000;
        boolean drawn = false;
        // The preview build demonstrates the check mark on the local player, visible in third person (F5).
        boolean demo = StaffPreview.ENABLED && !client.options.getPerspective().isFirstPerson();
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (player == client.player && !demo || player.isInvisible() || player.squaredDistanceTo(client.player) > RANGE * RANGE) continue;
            Mark mark = marks.get(player.getGameProfile().getName().toLowerCase(Locale.ROOT));
            if (mark == null) continue;
            Vec3d pos = player.getLerpedPos(delta);
            // Just above the vanilla nametag (height + 0.5), lower while sneaking like the nametag itself.
            double y = pos.y + player.getHeight() + (player.isSneaking() ? .55 : .8);
            matrices.push();
            matrices.translate(pos.x - camera.x, y - camera.y, pos.z - camera.z);
            matrices.multiply(context.camera().getRotation());
            matrices.scale(.025f, -.025f, .025f);
            Text text = Text.literal(mark.text());
            float x = -font.getWidth(text) / 2f;
            // Like a vanilla nametag: the backdrop first, then the glyphs, so the backdrop never covers the text.
            font.draw(text, x, 0, 0x05FFFFFF, false, matrices.peek().getPositionMatrix(), consumers,
                    TextRenderer.TextLayerType.NORMAL, background, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            consumers.draw();
            font.draw(text, x, 0, mark.color(), false, matrices.peek().getPositionMatrix(), consumers,
                    TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            matrices.pop();
            drawn = true;
        }
        if (drawn) consumers.draw();
    }

    /** The accent lifted towards white: readable in the world, still recognisably the accent. */
    private static int light(int accent) { return RxStyle.mix(0xFF000000 | accent, 0xFFFFFFFF, .45f); }

    /** Lower-case player name to label; the own check wins over queue counts. */
    private static Map<String, Mark> marks() {
        Map<String, Mark> marks = new HashMap<>();
        boolean english = StaffConfig.get().english();
        if (StaffLiveData.reportsFresh()) {
            String me = StaffStatisticsRuntime.moderatorId();
            for (StaffLiveData.Report report : StaffLiveData.rawReports()) {
                if (report.count() <= 0 || report.name() == null) continue;
                boolean mine = report.owner() != null && report.owner().equalsIgnoreCase(me);
                boolean taken = report.owner() != null && !report.owner().isEmpty();
                String text = (english ? "Reports: " : "Жалоб: ") + report.count()
                        + (mine ? (english ? ", yours" : ", у тебя") : taken ? (english ? ", taken" : ", в работе") : "");
                marks.put(report.name().toLowerCase(Locale.ROOT), new Mark(text, mine ? light(RxStyle.accent()) : 0xFFFFD27A));
            }
        }
        StaffLiveData.Check check = StaffLiveData.check();
        if (check != null && check.player() != null) {
            long seconds = Math.max(0, check.remainingNow()) / 1000;
            String text = (english ? "Check " : "Проверка ") + String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
            marks.put(check.player().toLowerCase(Locale.ROOT), new Mark(text, light(RxStyle.accent())));
            if (StaffPreview.ENABLED && MinecraftClient.getInstance().player != null)
                marks.put(MinecraftClient.getInstance().player.getGameProfile().getName().toLowerCase(Locale.ROOT), new Mark(text, light(RxStyle.accent())));
        }
        return marks;
    }
}
