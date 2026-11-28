package com.p10.addon;

import com.p10.addon.modules.*;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class P10Addon extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("P10");

    @Override
    public void onInitialize() {
        LOG.info("Loading P10 Addon");
        Modules.get().add(new SusChunkFinder());
        Modules.get().add(new P10Esp());
        Modules.get().add(new P10Debug());
        Modules.get().add(new P10SpawnerEsp());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.p10.addon";
    }
}
