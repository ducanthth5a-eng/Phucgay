package com.p10.addon.modules;

import com.p10.addon.P10Addon;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.util.math.BlockPos;

/** Spawner ESP (ý tưởng từ ArrowSpawnerESP). */
public class P10SpawnerEsp extends Module {
    private final SettingGroup sg = settings.getDefaultGroup();
    private final Setting<ShapeMode> shapeMode = sg.add(new EnumSetting.Builder<ShapeMode>().name("shape-mode").defaultValue(ShapeMode.Both).build());
    private final Setting<SettingColor> side = sg.add(new ColorSetting.Builder().name("side-color").defaultValue(new SettingColor(255, 220, 0, 40)).build());
    private final Setting<SettingColor> line = sg.add(new ColorSetting.Builder().name("line-color").defaultValue(new SettingColor(255, 220, 0, 255)).build());
    private final Setting<Boolean> tracers = sg.add(new BoolSetting.Builder().name("tracers").defaultValue(true).build());
    private final Setting<Boolean> chat = sg.add(new BoolSetting.Builder().name("chat-notify").defaultValue(false).build());

    private final java.util.Set<BlockPos> seen = new java.util.HashSet<>();

    public P10SpawnerEsp() {
        super(P10Addon.CATEGORY, "p10-spawner-esp", "Hiển thị spawner.");
    }

    @Override public void onActivate() { seen.clear(); }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null) return;
        for (BlockEntity be : Utils.blockEntities()) {
            if (!(be instanceof MobSpawnerBlockEntity)) continue;
            BlockPos p = be.getPos();
            event.renderer.box(p, side.get(), line.get(), shapeMode.get(), 0);
            if (tracers.get())
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
                    p.getX() + .5, p.getY() + .5, p.getZ() + .5, line.get());
            if (chat.get() && seen.add(p)) info("Spawner tại %d %d %d", p.getX(), p.getY(), p.getZ());
        }
    }
}
