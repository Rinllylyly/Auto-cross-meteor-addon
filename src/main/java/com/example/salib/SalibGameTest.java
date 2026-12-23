package com.example.salib;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

/** Tes sementara, tidak ikut ke jar rilis. */
public class SalibGameTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        System.out.println("SALIB meteor " + MeteorClient.VERSION + " build " + MeteorClient.BUILD_NUMBER);

        // Ringankan beban: runner CI merender tanpa GPU
        context.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(2);
            mc.options.getSimulationDistance().setValue(5);
        });

        try (TestSingleplayerContext sp = context.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("gamemode survival @a");
            context.waitTicks(20);

            scenario(context, sp, "default", null, 0, 64, 5, 1, 4, true, 7);
            scenario(context, sp, "besar-delay1", null, 0, 64, 6, 2, 1, true, 10);
            scenario(context, sp, "tanpa-rotate-slot6", null, 5, 64, 5, 1, 4, false, 7);
            scenario(context, sp, "jalan-tanah", "dirt_path", 0, 64, 5, 1, 4, true, 7);
            scenario(context, sp, "farmland", "farmland", 0, 64, 5, 1, 4, true, 7);
            scenario(context, sp, "slab", "smooth_stone_slab", 0, 64, 5, 1, 4, true, 7);
            scenario(context, sp, "rumput-tinggi", "grass", 0, 64, 5, 1, 4, true, 7);
            scenario(context, sp, "cobble-kurang", null, 0, 3, 5, 1, 4, true, 3);
            scenario(context, sp, "meja-crafting", "crafting_table", 0, 64, 5, 1, 4, true, 0);

            // Keluar dunia saat modul aktif: harus mati sendiri
            move(context, sp);
            sp.getServer().runCommand("item replace entity @p hotbar.0 with cobblestone 64");
            context.waitTicks(10);
            context.runOnClient(mc -> Modules.get().get(AutoSalib.class).enable());
            context.waitTicks(2);
        }

        context.waitTicks(20);
        boolean active = context.computeOnClient(mc -> Modules.get().get(AutoSalib.class).isActive());
        report("keluar-dunia", !active, "aktif=" + active);

        if (!failures.isEmpty()) throw new AssertionError("SALIB gagal: " + failures);
    }

    private void move(ClientGameTestContext context, TestSingleplayerContext sp) {
        sp.getServer().runCommand("execute as @p at @s run tp @s ~12 ~1 ~ 0 0");
        context.waitTicks(30);
    }

    @SuppressWarnings("unchecked")
    private void scenario(ClientGameTestContext context, TestSingleplayerContext sp, String name, String ground,
                          int slot, int count, int height, int arm, int delay, boolean rotate, int expected) {
        move(context, sp);
        if ("grass".equals(ground)) {
            sp.getServer().runCommand("execute at @p run fill ~-4 ~ ~1 ~4 ~ ~5 short_grass");
        } else if ("smooth_stone_slab".equals(ground)) {
            // Pemain dan area salib berdiri di atas slab
            sp.getServer().runCommand("execute at @p run fill ~-4 ~ ~-1 ~4 ~ ~5 smooth_stone_slab");
            sp.getServer().runCommand("execute as @p at @s run tp @s ~ ~0.6 ~");
        } else if (ground != null) {
            sp.getServer().runCommand("execute at @p run fill ~-4 ~-1 ~-1 ~4 ~-1 ~5 " + ground);
        }
        sp.getServer().runCommand("clear @p");
        sp.getServer().runCommand("item replace entity @p hotbar." + slot + " with cobblestone " + count);
        context.waitTicks(30);

        context.runOnClient(mc -> {
            mc.player.getInventory().setSelectedSlot(0);
            AutoSalib module = Modules.get().get(AutoSalib.class);
            ((Setting<Integer>) module.settings.get("tinggi")).set(height);
            ((Setting<Integer>) module.settings.get("lengan")).set(arm);
            ((Setting<Integer>) module.settings.get("delay")).set(delay);
            ((Setting<Boolean>) module.settings.get("rotate")).set(rotate);
        });

        double y = context.computeOnClient(mc -> mc.player.getY());
        BlockPos pos = context.computeOnClient(mc -> mc.player.getBlockPos());
        BlockPos feet = BlockPos.ofFloored(pos.getX(), y + 0.5, pos.getZ());
        BlockPos base = feet.offset(Direction.SOUTH, 2);

        context.runOnClient(mc -> Modules.get().get(AutoSalib.class).enable());
        context.waitTicks(220);

        List<BlockPos> targets = new ArrayList<>();
        for (int i = 0; i < height; i++) targets.add(base.up(i));
        for (int i = 1; i <= arm; i++) {
            targets.add(base.up(height - 2).offset(Direction.EAST, i));
            targets.add(base.up(height - 2).offset(Direction.WEST, i));
        }

        int inShape = sp.getServer().computeOnServer(server -> (int) targets.stream()
            .filter(p -> server.getOverworld().getBlockState(p).isOf(Blocks.COBBLESTONE)).count());
        int total = sp.getServer().computeOnServer(server -> (int) BlockPos.stream(base.add(-5, -2, -5), base.add(5, 9, 5))
            .filter(p -> server.getOverworld().getBlockState(p).isOf(Blocks.COBBLESTONE)).count());
        boolean active = context.computeOnClient(mc -> Modules.get().get(AutoSalib.class).isActive());

        context.takeScreenshot(name);
        report(name, inShape == expected && total == expected && !active,
            "y=" + y + " di-bentuk=" + inShape + " total=" + total + " harap=" + expected + " aktif=" + active);
        context.runOnClient(mc -> Modules.get().get(AutoSalib.class).disable());
    }

    private void report(String name, boolean ok, String detail) {
        System.out.println("SALIB " + (ok ? "PASS " : "FAIL ") + name + " " + detail);
        if (!ok) failures.add(name);
    }
}
