package com.example.salib;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class AutoSalib extends Module {
    /** Posisi balok yang mau dipasang, dan sisi mana yang menempel ke balok penopang. */
    private record Target(BlockPos pos, Direction toSupport) {}

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> height = sgGeneral.add(new IntSetting.Builder()
        .name("tinggi")
        .description("Tinggi tiang salib.")
        .defaultValue(5)
        .range(3, 6)
        .sliderRange(3, 6)
        .build()
    );

    private final Setting<Integer> arm = sgGeneral.add(new IntSetting.Builder()
        .name("lengan")
        .description("Panjang lengan di tiap sisi.")
        .defaultValue(1)
        .range(1, 2)
        .sliderRange(1, 2)
        .build()
    );

    private final Setting<Integer> distance = sgGeneral.add(new IntSetting.Builder()
        .name("jarak")
        .description("Jarak salib di depan kamu.")
        .defaultValue(2)
        .range(2, 3)
        .sliderRange(2, 3)
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Jeda antar balok dalam tick (20 tick = 1 detik).")
        .defaultValue(4)
        .range(1, 20)
        .sliderRange(1, 20)
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Menghadap ke balok saat memasang.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> render = sgGeneral.add(new BoolSetting.Builder()
        .name("preview")
        .description("Tampilkan kotak di posisi balok yang belum terpasang.")
        .defaultValue(true)
        .build()
    );

    private final List<Target> targets = new ArrayList<>();
    private int timer;
    private int idleTicks;
    private int lastRemaining;
    private int doneTicks;
    private World world;

    public AutoSalib() {
        super(Categories.World, "auto-salib", "Membuat salib dari cobblestone secara otomatis.");
    }

    @Override
    public void onActivate() {
        targets.clear();
        timer = 0;
        idleTicks = 0;
        doneTicks = 0;
        world = mc.world;

        Direction facing = mc.player.getHorizontalFacing();
        Direction right = facing.rotateYClockwise();
        BlockPos feet = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() + 0.5, mc.player.getZ());
        BlockPos base = feet.offset(facing, distance.get());

        // Tiang, dari bawah ke atas
        for (int y = 0; y < height.get(); y++) {
            targets.add(new Target(base.up(y), Direction.DOWN));
        }

        // Lengan, satu balok di bawah puncak, dari dalam ke luar
        BlockPos center = base.up(height.get() - 2);
        for (int i = 1; i <= arm.get(); i++) {
            targets.add(new Target(center.offset(right, i), right.getOpposite()));
            targets.add(new Target(center.offset(right.getOpposite(), i), right));
        }

        for (Target target : targets) {
            if (!mc.world.getBlockState(target.pos()).isReplaceable()
                && !mc.world.getBlockState(target.pos()).isOf(Blocks.COBBLESTONE)) {
                error("Tempatnya terhalang balok lain. Cari area yang kosong.");
                toggle();
                return;
            }
        }

        BlockState ground = mc.world.getBlockState(base.down());
        if (ground.isReplaceable() || BlockUtils.isClickable(ground.getBlock())) {
            error("Tidak ada tanah biasa di bawah salib.");
            toggle();
            return;
        }

        lastRemaining = targets.size();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        // Pindah dimensi: posisi lama sudah tidak berlaku
        if (mc.world != world) {
            toggle();
            return;
        }

        List<Target> remaining = targets.stream()
            .filter(t -> mc.world.getBlockState(t.pos()).isReplaceable())
            .toList();

        if (remaining.isEmpty()) {
            // Tunggu 1 detik, karena server bisa membatalkan balok yang sudah tampak terpasang
            if (++doneTicks >= 20) {
                info("Salib selesai.");
                toggle();
            }
            return;
        }
        doneTicks = 0;

        // Berhenti kalau lama tidak ada kemajuan (ditolak server, terlalu jauh, terhalang)
        if (remaining.size() < lastRemaining) {
            lastRemaining = remaining.size();
            idleTicks = 0;
        } else if (++idleTicks > 100) {
            error("Tidak bisa lanjut: cek jarak, penghalang, atau izin membangun di server.");
            toggle();
            return;
        }

        if (timer > 0) {
            timer--;
            return;
        }

        FindItemResult cobble = InvUtils.findInHotbar(Items.COBBLESTONE);
        if (!cobble.found()) {
            error("Cobblestone di hotbar habis.");
            toggle();
            return;
        }

        for (Target target : remaining) {
            if (place(target, cobble)) {
                timer = delay.get() - 1;
                return;
            }
        }
    }

    private boolean place(Target target, FindItemResult cobble) {
        BlockPos support = target.pos().offset(target.toSupport());

        // Balok penopang harus sudah ada, dan bukan peti/crafting table dsb.
        if (mc.world.getBlockState(support).isReplaceable()) return false;
        if (BlockUtils.isClickable(mc.world.getBlockState(support).getBlock())) return false;
        if (!mc.player.canInteractWithBlockAt(support, 0)) return false;
        if (!BlockUtils.canPlaceBlock(target.pos(), true, Blocks.COBBLESTONE)) return false;

        Direction face = target.toSupport().getOpposite();
        Vec3d hit = Vec3d.ofCenter(support).add(
            face.getOffsetX() * 0.5,
            face.getOffsetY() * 0.5,
            face.getOffsetZ() * 0.5
        );
        BlockHitResult result = new BlockHitResult(hit, face, support, false);

        Runnable action = () -> {
            if (cobble.isOffhand()) {
                BlockUtils.interact(result, Hand.OFF_HAND, true);
            } else {
                InvUtils.swap(cobble.slot(), true);
                BlockUtils.interact(result, Hand.MAIN_HAND, true);
                InvUtils.swapBack();
            }
        };

        if (rotate.get()) Rotations.rotate(Rotations.getYaw(hit), Rotations.getPitch(hit), 50, action);
        else action.run();

        return true;
    }

    // Jangan lanjut membangun sendiri setelah keluar dan masuk server lagi
    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        toggle();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!render.get()) return;

        SettingColor side = new SettingColor(150, 150, 150, 40);
        SettingColor line = new SettingColor(220, 220, 220, 255);

        for (Target target : targets) {
            if (mc.world.getBlockState(target.pos()).isReplaceable()) {
                event.renderer.box(target.pos(), side, line, ShapeMode.Both, 0);
            }
        }
    }
}
