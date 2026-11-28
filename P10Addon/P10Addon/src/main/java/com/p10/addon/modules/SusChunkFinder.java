package com.p10.addon.modules;

import com.p10.addon.P10Addon;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.*;
import net.minecraft.block.entity.BeehiveBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sus Chunk Finder - đánh dấu chunk có dấu hiệu người chơi (base / farm / hoạt động).
 * Heuristic (lấy ý tưởng từ các detector đọc được của ArrowAddon, code viết lại):
 *  - Rotated deepslate: deepslate tự nhiên luôn có axis Y, axis X/Z => do người đặt.
 *  - Chuỗi dây leo / kelp quá dài bất thường.
 *  - Tổ ong / tổ ong (bee nest, beehive) nhiều.
 *  - Cụm amethyst bud/cluster nằm ngoài vùng deepslate sâu (tuỳ chọn).
 */
public class SusChunkFinder extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgDetect = settings.createGroup("Detectors");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> threshold = sgGeneral.add(new IntSetting.Builder()
        .name("score-threshold").description("Điểm tối thiểu để chunk bị coi là đáng ngờ.")
        .defaultValue(6).min(1).sliderMax(50).build());
    private final Setting<Integer> perTick = sgGeneral.add(new IntSetting.Builder()
        .name("chunks-per-tick").description("Số chunk quét mỗi tick (giảm nếu lag).")
        .defaultValue(2).min(1).sliderMax(8).build());
    private final Setting<Boolean> chat = sgGeneral.add(new BoolSetting.Builder()
        .name("chat-notify").description("Báo trong chat khi tìm thấy chunk đáng ngờ.").defaultValue(true).build());

    private final Setting<Boolean> rotatedDeepslate = sgDetect.add(new BoolSetting.Builder()
        .name("rotated-deepslate").defaultValue(true).build());
    private final Setting<Integer> rotatedWeight = sgDetect.add(new IntSetting.Builder()
        .name("rotated-deepslate-weight").defaultValue(2).min(1).sliderMax(10)
        .visible(rotatedDeepslate::get).build());
    private final Setting<Boolean> longVines = sgDetect.add(new BoolSetting.Builder()
        .name("long-vines").defaultValue(true).build());
    private final Setting<Integer> vineChainMin = sgDetect.add(new IntSetting.Builder()
        .name("vine-chain-min").description("Độ dài chuỗi dây leo thẳng đứng tối thiểu.")
        .defaultValue(24).min(8).sliderMax(64).visible(longVines::get).build());
    private final Setting<Boolean> grownKelp = sgDetect.add(new BoolSetting.Builder()
        .name("grown-kelp").description("Kelp đã đạt age tối đa (25) – thường do farm.").defaultValue(true).build());
    private final Setting<Boolean> hives = sgDetect.add(new BoolSetting.Builder()
        .name("beehives").defaultValue(true).build());
    private final Setting<Integer> hiveMin = sgDetect.add(new IntSetting.Builder()
        .name("beehive-min").defaultValue(3).min(1).sliderMax(20).visible(hives::get).build());

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode").defaultValue(ShapeMode.Both).build());
    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color").defaultValue(new SettingColor(255, 60, 60, 40)).build());
    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color").defaultValue(new SettingColor(255, 60, 60, 220)).build());
    private final Setting<Integer> renderRange = sgRender.add(new IntSetting.Builder()
        .name("render-range-chunks").defaultValue(24).min(2).sliderMax(64).build());

    private final Queue<WorldChunk> queue = new ArrayDeque<>();
    private final Map<ChunkPos, Result> sus = new ConcurrentHashMap<>();

    private record Result(int score, String reason, int minY, int maxY) {}

    public SusChunkFinder() {
        super(P10Addon.CATEGORY, "p10-sus-chunk-finder", "Tìm chunk có dấu hiệu hoạt động của người chơi.");
    }

    @Override
    public void onActivate() {
        queue.clear();
        sus.clear();
        // Quét luôn các chunk đã tải
        if (mc.world == null || mc.player == null) return;
        int r = mc.options.getViewDistance().getValue();
        ChunkPos c = mc.player.getChunkPos();
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                WorldChunk ch = mc.world.getChunkManager().getWorldChunk(c.x + x, c.z + z);
                if (ch != null) queue.add(ch);
            }
    }

    @Override
    public void onDeactivate() {
        queue.clear();
        sus.clear();
    }

    @EventHandler
    private void onChunk(ChunkDataEvent event) {
        queue.add(event.chunk);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.world == null) return;
        for (int i = 0; i < perTick.get() && !queue.isEmpty(); i++) {
            WorldChunk chunk = queue.poll();
            if (chunk == null) continue;
            analyze(chunk);
        }
    }

    private void analyze(WorldChunk chunk) {
        int score = 0;
        StringBuilder why = new StringBuilder();
        int minY = chunk.getBottomY(), maxY = chunk.getBottomY() + 16;

        int rotated = 0, kelp = 0, vineRuns = 0;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        ChunkSection[] sections = chunk.getSectionArray();

        for (int si = 0; si < sections.length; si++) {
            ChunkSection sec = sections[si];
            if (sec == null || sec.isEmpty()) continue;
            // Bỏ qua nhanh section không có block cần quan tâm
            if (!sec.hasAny(this::interesting)) continue;
            int baseY = chunk.getBottomY() + si * 16;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState s = sec.getBlockState(x, y, z);
                if (!interesting(s)) continue;
                Block b = s.getBlock();
                int wx = chunk.getPos().getStartX() + x, wz = chunk.getPos().getStartZ() + z, wy = baseY + y;

                if (rotatedDeepslate.get() && b instanceof PillarBlock && isDeepslateLike(b)
                    && s.get(PillarBlock.AXIS) != net.minecraft.util.math.Direction.Axis.Y) {
                    rotated++;
                    minY = Math.min(minY, wy); maxY = Math.max(maxY, wy);
                } else if (grownKelp.get() && b == Blocks.KELP && s.get(KelpBlock.AGE) >= 25) {
                    kelp++;
                } else if (longVines.get() && isVine(b)) {
                    // chỉ đếm từ block thấp nhất của chuỗi để tránh đếm lặp
                    pos.set(wx, wy - 1, wz);
                    if (isVine(chunk.getBlockState(pos).getBlock())) continue;
                    int len = 1;
                    pos.set(wx, wy + 1, wz);
                    while (len < 128 && wy + len < chunk.getBottomY() + chunk.getHeight()
                        && isVine(chunk.getBlockState(pos).getBlock())) { len++; pos.set(wx, wy + len, wz); }
                    if (len >= vineChainMin.get()) vineRuns++;
                }
            }
        }

        if (rotated > 0) { score += rotated * rotatedWeight.get(); why.append("rotated deepslate x").append(rotated).append(' '); }
        if (kelp >= 3) { score += kelp / 3; why.append("grown kelp x").append(kelp).append(' '); }
        if (vineRuns > 0) { score += vineRuns * 3; why.append("long vines x").append(vineRuns).append(' '); }

        if (hives.get()) {
            int h = 0;
            for (BlockEntity be : chunk.getBlockEntities().values()) if (be instanceof BeehiveBlockEntity) h++;
            if (h >= hiveMin.get()) { score += h; why.append("beehives x").append(h).append(' '); }
        }

        ChunkPos cp = chunk.getPos();
        if (score >= threshold.get()) {
            boolean isNew = sus.put(cp, new Result(score, why.toString().trim(), minY, maxY)) == null;
            if (isNew && chat.get())
                info("Sus chunk (%d, %d) score=%d: %s", cp.x, cp.z, score, why.toString().trim());
        } else sus.remove(cp);
    }

    private boolean interesting(BlockState s) {
        Block b = s.getBlock();
        return isDeepslateLike(b) || b == Blocks.KELP || isVine(b);
    }

    private static boolean isDeepslateLike(Block b) {
        return b == Blocks.DEEPSLATE || b == Blocks.INFESTED_DEEPSLATE;
    }

    private static boolean isVine(Block b) {
        return b == Blocks.VINE || b == Blocks.CAVE_VINES || b == Blocks.CAVE_VINES_PLANT
            || b == Blocks.WEEPING_VINES || b == Blocks.WEEPING_VINES_PLANT
            || b == Blocks.TWISTING_VINES || b == Blocks.TWISTING_VINES_PLANT;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null) return;
        ChunkPos me = mc.player.getChunkPos();
        int range = renderRange.get();
        double y = mc.player.getY();
        for (Map.Entry<ChunkPos, Result> e : sus.entrySet()) {
            ChunkPos c = e.getKey();
            if (Math.abs(c.x - me.x) > range || Math.abs(c.z - me.z) > range) continue;
            event.renderer.box(c.getStartX(), y - 1, c.getStartZ(), c.getEndX() + 1, y, c.getEndZ() + 1,
                sideColor.get(), lineColor.get(), shapeMode.get(), 0);
        }
    }

    @Override
    public String getInfoString() {
        return String.valueOf(sus.size());
    }
}
