package com.p10.addon.modules;

import com.p10.addon.P10Addon;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.ChunkPos;

import java.util.*;

/**
 * P10 Debug - Block Entity Debug: thống kê block entity theo chunk / theo loại,
 * đánh dấu chunk có số lượng block entity cao (lag machine, kho ẩn, farm lớn)
 * và các block entity "hiếm" (command block, structure block, jigsaw, gateway...).
 */
public class P10Debug extends Module {
    private final SettingGroup sg = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> interval = sg.add(new IntSetting.Builder().name("update-interval-ticks").defaultValue(40).min(5).sliderMax(200).build());
    private final Setting<Integer> chunkThreshold = sg.add(new IntSetting.Builder().name("chunk-threshold").description("Số block entity / chunk để bị đánh dấu.").defaultValue(60).min(5).sliderMax(500).build());
    private final Setting<Boolean> report = sg.add(new BoolSetting.Builder().name("chat-report").description("In top loại block entity vào chat mỗi khi có chunk vượt ngưỡng mới.").defaultValue(true).build());
    private final Setting<Boolean> rareOnly = sg.add(new BoolSetting.Builder().name("highlight-rare").description("Đánh dấu command block / structure block / jigsaw / end gateway.").defaultValue(true).build());

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>().name("shape-mode").defaultValue(ShapeMode.Both).build());
    private final Setting<SettingColor> chunkColor = sgRender.add(new ColorSetting.Builder().name("heavy-chunk-color").defaultValue(new SettingColor(255, 140, 0, 60)).build());
    private final Setting<SettingColor> rareColor = sgRender.add(new ColorSetting.Builder().name("rare-color").defaultValue(new SettingColor(0, 255, 200, 255)).build());

    private final Map<ChunkPos, Integer> heavy = new HashMap<>();
    private final List<BlockEntity> rare = new ArrayList<>();
    private final Set<ChunkPos> reported = new HashSet<>();
    private int timer;

    public P10Debug() {
        super(P10Addon.CATEGORY, "p10-debug", "Debug block entity theo chunk.");
    }

    @Override
    public void onActivate() { heavy.clear(); rare.clear(); reported.clear(); timer = 0; }

    @EventHandler
    private void onTick(TickEvent.Post e) {
        if (mc.world == null || ++timer < interval.get()) return;
        timer = 0;

        Map<ChunkPos, Integer> perChunk = new HashMap<>();
        Map<ChunkPos, Map<String, Integer>> perType = new HashMap<>();
        List<BlockEntity> rareNow = new ArrayList<>();

        for (BlockEntity be : Utils.blockEntities()) {
            ChunkPos cp = new ChunkPos(be.getPos());
            perChunk.merge(cp, 1, Integer::sum);
            String id = Registries.BLOCK_ENTITY_TYPE.getId(be.getType()).getPath();
            perType.computeIfAbsent(cp, k -> new HashMap<>()).merge(id, 1, Integer::sum);
            if (rareOnly.get() && isRare(id)) rareNow.add(be);
        }

        heavy.clear();
        for (var en : perChunk.entrySet()) {
            if (en.getValue() < chunkThreshold.get()) continue;
            heavy.put(en.getKey(), en.getValue());
            if (report.get() && reported.add(en.getKey())) {
                StringBuilder sb = new StringBuilder();
                perType.get(en.getKey()).entrySet().stream()
                    .sorted((a, b) -> b.getValue() - a.getValue()).limit(5)
                    .forEach(t -> sb.append(t.getKey()).append(" x").append(t.getValue()).append(", "));
                info("Chunk (%d, %d): %d block entities -> %s", en.getKey().x, en.getKey().z, en.getValue(), sb);
            }
        }
        reported.retainAll(heavy.keySet());
        rare.clear();
        rare.addAll(rareNow);
    }

    private static boolean isRare(String id) {
        return id.equals("command_block") || id.equals("structure_block") || id.equals("jigsaw") || id.equals("end_gateway");
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null) return;
        double y = mc.player.getY();
        for (ChunkPos c : heavy.keySet())
            event.renderer.box(c.getStartX(), y - 1, c.getStartZ(), c.getEndX() + 1, y, c.getEndZ() + 1,
                chunkColor.get(), chunkColor.get(), shapeMode.get(), 0);
        for (BlockEntity be : rare)
            event.renderer.box(be.getPos(), rareColor.get(), rareColor.get(), shapeMode.get(), 0);
    }

    @Override
    public String getInfoString() {
        return heavy.size() + "/" + rare.size();
    }
}
