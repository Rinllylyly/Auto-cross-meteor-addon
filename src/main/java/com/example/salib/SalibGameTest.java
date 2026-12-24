package com.example.salib;

import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import javax.management.ObjectName;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** Tes sementara, tidak ikut ke jar rilis. */
public class SalibGameTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestSingleplayerContext sp;

    /** Posisi awal satu skenario. */
    private record Site(BlockPos feet, Direction facing, Direction right) {
        BlockPos base() { return feet.offset(facing, 2); }
    }

    private int height = 5, arm = 1;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        context = ctx;
        context.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(2);
            mc.options.getSimulationDistance().setValue(5);
        });

        WeakReference<Object> oldWorld;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            sp = world;
            sp.getClientWorld().waitForChunksRender();
            command("gamemode survival @a");
            command("difficulty peaceful");
            context.waitTicks(20);

            row("deret-3", 0, 3, 3);
            row("hadap-barat", 90, 3, 3);
            row("jarak-1", -90, 1, 2);

            { // pemain menoleh di tengah jalan
                Site s = prepare(180);
                give("hotbar.0", 64);
                start(3, 3, true);
                context.waitTicks(8);
                context.runOnClient(mc -> { mc.player.setYaw(37); mc.player.setPitch(20); });
                waitInactive(1200);
                check("menoleh", s, 6, 3, 21);
            }

            { // lengan 2, tinggi 6
                height = 6;
                arm = 2;
                Site s = prepare(0);
                give("hotbar.0", 64);
                start(2, 3, true);
                waitInactive(1200);
                check("besar", s, 8, 2, 20);
                height = 5;
                arm = 1;
            }

            { // isi ulang dari inventory, tanpa batas, berhenti di penghalang
                Site s = prepare(0);
                setblock(s.base().offset(s.right(), 12), "stone");
                give("hotbar.0", 4);
                give("inventory.3", 64);
                start(0, 3, true);
                waitInactive(1200);
                check("isi-ulang-penghalang", s, 6, 2, 14);
            }

            { // cobblestone habis: tunggu, lalu lanjut sendiri
                Site s = prepare(0);
                give("hotbar.0", 10);
                start(2, 3, true);
                context.waitTicks(300);
                int placed = total(s);
                boolean waiting = active();
                give("hotbar.0", 64);
                waitInactive(600);
                report("tunggu-cobble-sebelum", placed == 10 && waiting, "terpasang=" + placed + " aktif=" + waiting);
                check("tunggu-cobble-sesudah", s, 6, 2, 14);
            }

            unsafe("lubang", s -> setblock(s.feet().offset(s.right(), 3).down(), "air"));
            unsafe("tembok", s -> setblock(s.feet().offset(s.right(), 3), "stone"));
            unsafe("lava", s -> setblock(s.feet().offset(s.right(), 4).down(), "lava"));

            { // mode jalan manual
                Site s = prepare(0);
                give("hotbar.0", 64);
                start(2, 3, false);
                context.waitTicks(150);
                Vec3d before = position();
                boolean ok = active() && total(s) == 7;
                context.waitTicks(40);
                report("manual-menunggu", ok && position().distanceTo(before) < 0.05, "total=" + total(s) + " aktif=" + active());
                BlockPos next = s.feet().offset(s.right(), 6);
                command("tp @p " + (next.getX() + 0.5) + " " + next.getY() + " " + (next.getZ() + 0.5));
                waitInactive(600);
                check("manual-lanjut", s, 6, 2, 14);
            }

            { // jalan tanah
                Site s = prepare(0);
                command("execute at @p run fill ~-16 ~-1 ~-2 ~4 ~-1 ~6 dirt_path");
                context.waitTicks(10);
                give("hotbar.0", 64);
                start(2, 3, true);
                waitInactive(1200);
                check("jalan-tanah", s, 6, 2, 14);
            }

            { // matikan saat sedang jalan
                Site s = prepare(0);
                give("hotbar.0", 64);
                start(0, 3, true);
                Vec3d origin = position();
                for (int i = 0; i < 600 && position().distanceTo(origin) < 2; i++) context.waitTicks(1);
                context.runOnClient(mc -> module().disable());
                context.waitTicks(20);
                Vec3d stopped = position();
                context.waitTicks(20);
                boolean key = context.computeOnClient(mc -> mc.options.rightKey.isPressed());
                report("mati-saat-jalan", !key && position().distanceTo(stopped) < 0.05 && total(s) == 7,
                    "tombol=" + key + " gerak=" + position().distanceTo(stopped) + " total=" + total(s));
            }

            manyRefills();
            fullHotbar();
            soak();
            toggles();

            { // keluar dunia saat aktif
                prepare(0);
                give("hotbar.0", 64);
                start(0, 3, true);
                context.waitTicks(45);
                oldWorld = context.computeOnClient(mc -> new WeakReference<Object>(mc.world));
            }
        }

        context.waitTicks(20);
        boolean stillActive = active();
        boolean key = context.computeOnClient(mc -> mc.options.rightKey.isPressed());
        report("keluar-dunia", !stillActive && !key, "aktif=" + stillActive + " tombol=" + key);
        afterLeave(oldWorld);

        if (!failures.isEmpty()) throw new AssertionError("SALIB gagal: " + failures);
    }

    /** Jumlah objek yang masih hidup setelah garbage collection. */
    private record Memory(long own, long targets, long lambdas, long colors, long worlds, long heapMb) {}

    private static Memory memory() {
        try {
            String text = (String) ManagementFactory.getPlatformMBeanServer().invoke(
                new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
                new Object[] { new String[0] }, new String[] { String[].class.getName() });
            long own = 0, targets = 0, lambdas = 0, colors = 0, worlds = 0;
            for (String line : text.split("\n")) {
                String[] part = line.trim().split("\\s+");
                if (part.length < 4 || !part[0].endsWith(":")) continue;
                long n = Long.parseLong(part[1]);
                String name = part[3];
                if (name.startsWith("com.example.salib.") && !name.contains("SalibGameTest")) own += n;
                if (name.equals("com.example.salib.AutoSalib$Target")) targets += n;
                if (name.startsWith("com.example.salib.AutoSalib$$Lambda")) lambdas += n;
                if (name.equals("meteordevelopment.meteorclient.utils.render.color.SettingColor")) colors += n;
                if (name.equals("net.minecraft.client.world.ClientWorld")) worlds += n;
            }
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() >> 20;
            return new Memory(own, targets, lambdas, colors, worlds, heap);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private int built() {
        return context.computeOnClient(mc -> {
            try {
                Field field = AutoSalib.class.getDeclaredField("built");
                field.setAccessible(true);
                return field.getInt(module());
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private void delay(int ticks) {
        context.runOnClient(mc -> ((Setting<Integer>) module().settings.get("delay")).set(ticks));
    }

    private void waitBuilt(int crosses) {
        for (int i = 0; i < 4000 && built() < crosses && active(); i += 10) context.waitTicks(10);
    }

    private void soak() {
        prepare(0);
        give("hotbar.0", 64);
        for (int i = 0; i < 5; i++) give("inventory." + i, 64);
        delay(1);
        start(40, 3, true);
        waitBuilt(5);
        Memory early = memory();
        waitBuilt(35);
        Memory late = memory();
        waitInactive(2000);
        int done = built();
        delay(4);
        report("soak-40-salib", done == 40 && late.own() <= early.own() + 10 && late.colors() <= early.colors() + 5,
            "dibuat=" + done + " setelah5=" + early + " setelah35=" + late);
    }

    private boolean cursorEmpty() {
        return context.computeOnClient(mc -> mc.player.currentScreenHandler.getCursorStack().isEmpty());
    }

    /** Hotbar dan inventory diisi tumpukan kecil, jadi harus isi ulang puluhan kali. */
    private void manyRefills() {
        Site s = prepare(0);
        give("hotbar.0", 5);
        for (int i = 0; i < 20; i++) give("inventory." + i, 5);
        start(15, 3, true);
        waitInactive(2400);
        List<BlockPos> shape = new ArrayList<>();
        for (int c = 0; c < 15; c++) {
            BlockPos base = s.base().offset(s.right(), 6 * c);
            for (int i = 0; i < 5; i++) shape.add(base.up(i));
            shape.add(base.up(3).offset(s.right(), 1));
            shape.add(base.up(3).offset(s.right(), -1));
        }
        int placed = count(shape);
        int built = built();
        boolean cursor = cursorEmpty();
        report("isi-ulang-20x", placed == 105 && built == 15 && cursor && !active(),
            "terpasang=" + placed + " salib=" + built + " kursorKosong=" + cursor);
    }

    private void fullHotbar() {
        Site s = prepare(0);
        for (int i = 0; i < 9; i++) command("item replace entity @p hotbar." + i + " with dirt 1");
        give("inventory.0", 64);
        start(2, 3, true);
        waitInactive(1200);
        check("isi-ulang-hotbar-penuh", s, 6, 2, 14);
        int dirt = context.computeOnClient(mc -> {
            int n = 0;
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getStack(i).isOf(net.minecraft.item.Items.DIRT)) n += mc.player.getInventory().getStack(i).getCount();
            }
            return n;
        });
        report("item-lain-tidak-hilang", dirt == 9 && cursorEmpty(), "dirt=" + dirt);
    }

    private void toggles() {
        prepare(0);
        give("hotbar.0", 64);
        cycle(1);
        Memory before = memory();
        cycle(50);
        Memory after = memory();
        report("nyala-mati-50x", after.own() <= before.own() + 10 && after.colors() <= before.colors() + 5,
            "sebelum=" + before + " sesudah=" + after);
    }

    private void cycle(int times) {
        for (int i = 0; i < times; i++) {
            start(0, 3, true);
            context.waitTicks(3);
            context.runOnClient(mc -> module().disable());
            context.waitTicks(1);
        }
    }

    private void afterLeave(WeakReference<Object> oldWorld) {
        List<String> held = context.computeOnClient(mc -> {
            List<String> names = new ArrayList<>();
            for (Field field : AutoSalib.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                try {
                    field.setAccessible(true);
                    Object value = field.get(module());
                    if (value instanceof net.minecraft.world.World || value instanceof net.minecraft.entity.Entity) {
                        names.add(field.getName());
                    }
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            }
            return names;
        });
        Memory m = memory();
        for (int i = 0; i < 5 && oldWorld.get() != null; i++) {
            context.waitTicks(20);
            m = memory();
        }
        report("modul-tidak-menahan-dunia", held.isEmpty(), "field=" + held);
        System.out.println("SALIB INFO dunia-lama masihAda=" + (oldWorld.get() != null) + " " + m);
    }

    private void row(String name, int yaw, int gap, int count) {
        Site s = prepare(yaw);
        give("hotbar.0", 64);
        start(count, gap, true);
        waitInactive(1200);
        check(name, s, 3 + gap, count, 7 * count);
    }

    /** Harus berhenti setelah salib pertama, tanpa bergerak ke bahaya. */
    private void unsafe(String name, java.util.function.Consumer<Site> hazard) {
        Site s = prepare(0);
        hazard.accept(s);
        context.waitTicks(10);
        give("hotbar.0", 64);
        Vec3d before = position();
        start(0, 3, true);
        waitInactive(600);
        double moved = position().distanceTo(before);
        report(name + "-diam", moved < 0.8, "bergerak=" + moved);
        check(name, s, 6, 1, 7);
    }

    private Site prepare(int yaw) {
        context.runOnClient(mc -> module().disable());
        command("execute as @p at @s run tp @s ~ -60 ~40 " + yaw + " 0");
        command("clear @p");
        context.waitTicks(40);
        BlockPos feet = context.computeOnClient(mc -> BlockPos.ofFloored(mc.player.getX(), mc.player.getY() + 0.5, mc.player.getZ()));
        Direction facing = context.computeOnClient(mc -> mc.player.getHorizontalFacing());
        return new Site(feet, facing, facing.rotateYClockwise());
    }

    @SuppressWarnings("unchecked")
    private void start(int limit, int gap, boolean walk) {
        context.runOnClient(mc -> {
            mc.player.getInventory().setSelectedSlot(0);
            AutoSalib module = module();
            ((Setting<Integer>) module.settings.get("tinggi")).set(height);
            ((Setting<Integer>) module.settings.get("lengan")).set(arm);
            ((Setting<Integer>) module.settings.get("jarak-antar-salib")).set(gap);
            ((Setting<Integer>) module.settings.get("jumlah-salib")).set(limit);
            ((Setting<Boolean>) module.settings.get("jalan-otomatis")).set(walk);
            module.enable();
        });
    }

    private AutoSalib module() {
        return Modules.get().get(AutoSalib.class);
    }

    private boolean active() {
        return context.computeOnClient(mc -> module().isActive());
    }

    private Vec3d position() {
        return context.computeOnClient(mc -> new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ()));
    }

    private void waitInactive(int ticks) {
        for (int i = 0; i < ticks && active(); i += 5) context.waitTicks(5);
        context.waitTicks(10);
    }

    private void command(String command) {
        sp.getServer().runCommand(command);
    }

    private void setblock(BlockPos p, String block) {
        command("setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + block);
    }

    private void give(String slot, int count) {
        command("item replace entity @p " + slot + " with cobblestone " + count);
        context.waitTicks(10);
    }

    private int count(List<BlockPos> positions) {
        return sp.getServer().computeOnServer(server -> (int) positions.stream()
            .filter(p -> server.getOverworld().getBlockState(p).isOf(Blocks.COBBLESTONE)).count());
    }

    /** Semua cobblestone di sekitar deretan, untuk mendeteksi balok salah tempat. */
    private int total(Site s) {
        BlockPos a = s.base().offset(s.right(), -6).offset(s.facing(), -8).down(2);
        BlockPos b = s.base().offset(s.right(), 30).offset(s.facing(), 6).up(9);
        List<BlockPos> all = new ArrayList<>();
        BlockPos.stream(a, b).forEach(p -> all.add(p.toImmutable()));
        return count(all);
    }

    private void check(String name, Site s, int step, int crosses, int expected) {
        List<BlockPos> shape = new ArrayList<>();
        for (int c = 0; c < crosses; c++) {
            BlockPos base = s.base().offset(s.right(), step * c);
            for (int i = 0; i < height; i++) shape.add(base.up(i));
            for (int i = 1; i <= arm; i++) {
                shape.add(base.up(height - 2).offset(s.right(), i));
                shape.add(base.up(height - 2).offset(s.right(), -i));
            }
        }
        int inShape = count(shape);
        int total = total(s);
        boolean on = active();
        report(name, inShape == expected && total == expected && !on,
            "hadap=" + s.facing() + " di-bentuk=" + inShape + " total=" + total + " harap=" + expected + " aktif=" + on);
    }

    private void report(String name, boolean ok, String detail) {
        System.out.println("SALIB " + (ok ? "PASS " : "FAIL ") + name + " " + detail);
        if (!ok) failures.add(name);
    }
}
