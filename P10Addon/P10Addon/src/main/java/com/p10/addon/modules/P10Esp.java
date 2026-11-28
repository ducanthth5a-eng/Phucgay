package com.p10.addon.modules;

import com.p10.addon.P10Addon;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.entity.*;
import net.minecraft.util.math.BlockPos;

import java.util.HashSet;
import java.util.Set;

/** P10 ESP - Storage ESP: hiển thị container với màu riêng cho từng loại, kèm tracer. */
public class P10Esp extends Module {
    private final SettingGroup sgTypes = settings.createGroup("Storage Types");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Boolean> chests = sgTypes.add(new BoolSetting.Builder().name("chests").defaultValue(true).build());
    private final Setting<SettingColor> chestColor = sgTypes.add(new ColorSetting.Builder().name("chest-color").defaultValue(new SettingColor(255, 160, 0, 255)).visible(chests::get).build());
    private final Setting<Boolean> trapped = sgTypes.add(new BoolSetting.Builder().name("trapped-chests").defaultValue(true).build());
    private final Setting<SettingColor> trappedColor = sgTypes.add(new ColorSetting.Builder().name("trapped-chest-color").defaultValue(new SettingColor(255, 0, 0, 255)).visible(trapped::get).build());
    private final Setting<Boolean> ender = sgTypes.add(new BoolSetting.Builder().name("ender-chests").defaultValue(true).build());
    private final Setting<SettingColor> enderColor = sgTypes.add(new ColorSetting.Builder().name("ender-chest-color").defaultValue(new SettingColor(120, 0, 255, 255)).visible(ender::get).build());
    private final Setting<Boolean> barrels = sgTypes.add(new BoolSetting.Builder().name("barrels").defaultValue(true).build());
    private final Setting<SettingColor> barrelColor = sgTypes.add(new ColorSetting.Builder().name("barrel-color").defaultValue(new SettingColor(255, 160, 0, 255)).visible(barrels::get).build());
    private final Setting<Boolean> shulkers = sgTypes.add(new BoolSetting.Builder().name("shulker-boxes").defaultValue(true).build());
    private final Setting<SettingColor> shulkerColor = sgTypes.add(new ColorSetting.Builder().name("shulker-color").defaultValue(new SettingColor(255, 0, 200, 255)).visible(shulkers::get).build());
    private final Setting<Boolean> hoppers = sgTypes.add(new BoolSetting.Builder().name("hoppers").defaultValue(false).build());
    private final Setting<SettingColor> hopperColor = sgTypes.add(new ColorSetting.Builder().name("hopper-color").defaultValue(new SettingColor(120, 120, 120, 255)).visible(hoppers::get).build());
    private final Setting<Boolean> dispensers = sgTypes.add(new BoolSetting.Builder().name("dispensers-droppers").defaultValue(false).build());
    private final Setting<SettingColor> dispenserColor = sgTypes.add(new ColorSetting.Builder().name("dispenser-color").defaultValue(new SettingColor(160, 160, 160, 255)).visible(dispensers::get).build());
    private final Setting<Boolean> furnaces = sgTypes.add(new BoolSetting.Builder().name("furnaces").defaultValue(false).build());
    private final Setting<SettingColor> furnaceColor = sgTypes.add(new ColorSetting.Builder().name("furnace-color").defaultValue(new SettingColor(200, 200, 200, 255)).visible(furnaces::get).build());

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>().name("shape-mode").defaultValue(ShapeMode.Both).build());
    private final Setting<Integer> fillOpacity = sgRender.add(new IntSetting.Builder().name("fill-opacity").defaultValue(40).range(0, 255).sliderMax(255).build());
    private final Setting<Boolean> tracers = sgRender.add(new BoolSetting.Builder().name("tracers").defaultValue(false).build());
    private final Setting<Integer> maxDistance = sgRender.add(new IntSetting.Builder().name("max-distance").description("0 = không giới hạn.").defaultValue(0).min(0).sliderMax(512).build());
    private final Setting<Boolean> mergeDouble = sgRender.add(new BoolSetting.Builder().name("merge-double-chests").description("Chỉ vẽ 1 box cho rương đôi.").defaultValue(true).build());

    private final Set<BlockPos> drawn = new HashSet<>();

    public P10Esp() {
        super(P10Addon.CATEGORY, "p10-esp", "ESP cho các block chứa đồ (storage ESP).");
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null) return;
        drawn.clear();
        int count = 0;
        double maxSq = maxDistance.get() == 0 ? Double.MAX_VALUE : Math.pow(maxDistance.get(), 2);

        for (BlockEntity be : Utils.blockEntities()) {
            SettingColor c = colorFor(be);
            if (c == null) continue;
            BlockPos p = be.getPos();
            if (mc.player.squaredDistanceTo(p.getX() + .5, p.getY() + .5, p.getZ() + .5) > maxSq) continue;
            if (!drawn.add(p)) continue;

            Color line = new Color(c);
            Color side = new Color(c.r, c.g, c.b, fillOpacity.get());

            double x1 = p.getX(), y1 = p.getY(), z1 = p.getZ(), x2 = x1 + 1, y2 = y1 + 1, z2 = z1 + 1;
            if (be instanceof ChestBlockEntity) {
                // Chest thấp hơn 1 block (14/16), rương đôi nối 2 ô
                y2 = y1 + 14 / 16.0;
                x1 += 1 / 16.0; x2 -= 1 / 16.0; z1 += 1 / 16.0; z2 -= 1 / 16.0;
                if (mergeDouble.get()) {
                    var st = be.getCachedState();
                    if (st.contains(net.minecraft.block.ChestBlock.CHEST_TYPE)
                        && st.get(net.minecraft.block.ChestBlock.CHEST_TYPE) != net.minecraft.block.enums.ChestType.SINGLE) {
                        BlockPos other = p.offset(net.minecraft.block.ChestBlock.getFacing(st));
                        if (drawn.contains(other)) continue; // ô còn lại đã vẽ
                        // mở rộng box sang ô kia
                        x1 = Math.min(p.getX(), other.getX()) + (p.getX() == other.getX() ? 1 / 16.0 : 1 / 16.0);
                        z1 = Math.min(p.getZ(), other.getZ()) + 1 / 16.0;
                        x2 = Math.max(p.getX(), other.getX()) + 1 - 1 / 16.0;
                        z2 = Math.max(p.getZ(), other.getZ()) + 1 - 1 / 16.0;
                    }
                }
            }
            event.renderer.box(x1, y1, z1, x2, y2, z2, side, line, shapeMode.get(), 0);
            if (tracers.get())
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
                    (x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2, line);
            count++;
        }
    }

    private SettingColor colorFor(BlockEntity be) {
        if (be instanceof TrappedChestBlockEntity) return trapped.get() ? trappedColor.get() : null; // trước ChestBlockEntity (là subclass)
        if (be instanceof ChestBlockEntity) return chests.get() ? chestColor.get() : null;
        if (be instanceof EnderChestBlockEntity) return ender.get() ? enderColor.get() : null;
        if (be instanceof BarrelBlockEntity) return barrels.get() ? barrelColor.get() : null;
        if (be instanceof ShulkerBoxBlockEntity) return shulkers.get() ? shulkerColor.get() : null;
        if (be instanceof HopperBlockEntity) return hoppers.get() ? hopperColor.get() : null;
        if (be instanceof DispenserBlockEntity) return dispensers.get() ? dispenserColor.get() : null; // Dropper là subclass
        if (be instanceof AbstractFurnaceBlockEntity) return furnaces.get() ? furnaceColor.get() : null;
        return null;
    }
}
