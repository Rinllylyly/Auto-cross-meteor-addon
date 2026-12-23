package com.example.salib;

import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class SalibAddon extends MeteorAddon {
    @Override
    public void onInitialize() {
        Modules.get().add(new AutoSalib());
    }

    @Override
    public String getPackage() {
        return "com.example.salib";
    }
}
