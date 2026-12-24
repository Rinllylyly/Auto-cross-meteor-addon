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
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
<<<<<<< HEAD
=======
import net.minecraft.util.shape.VoxelShape;
>>>>>>> main
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class AutoSalib extends Module {
    /** Posisi balok yang mau dipasang, dan sisi mana yang menempel ke balok penopang. */
    private record Target(BlockPos pos, Direction toSupport) {}

    private enum Phase { BUILD, WALK }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRow = settings.createGroup("Deretan");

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

    private final Setting<Integer> gap = sgRow.add(new IntSetting.Builder()
        .name("jarak-antar-salib")
        .description("Jumlah blok kosong di antara ujung lengan dua salib.")
        .defaultValue(3)
        .range(1, 8)
        .sliderRange(1, 8)
        .build()
    );

    private final Setting<Integer> limit = sgRow.add(new IntSetting.Builder()
        .name("jumlah-salib")
        .description("Berhenti setelah sekian salib. 0 = tanpa batas.")
        .defaultValue(0)
        .min(0)
        .sliderRange(0, 20)
        .build()
    );

    private final Setting<Boolean> autoWalk = sgRow.add(new BoolSetting.Builder()
        .name("jalan-otomatis")
        .description("Jalan sendiri ke salib berikutnya. Kalau mati, kamu yang jalan.")
        .defaultValue(true)
        .build()
    );

    private final List<Target> targets = new ArrayList<>();
    private Phase phase;
    private World world;

    // Disalin saat modul diaktifkan, supaya deretan tidak bergeser kalau setting diubah di tengah jalan
    private Direction facing;
    private Direction right;
    private BlockPos base;
    private int crossHeight;
    private int crossArm;
    private int standDistance;
    private int step;

    private int built;
    private int timer;
    private int idleTicks;
    private int doneTicks;
    private int lastRemaining;
    private int doneTicks;
    private World world;

    private int walkTicks;
    private double bestDistance;
    private int stuckTicks;
    private boolean pressing;
    private boolean waitingForCobble;

    public AutoSalib() {
        super(Categories.World, "auto-salib", "Membuat deretan salib dari cobblestone secara otomatis.");
    }

    @Override
    public void onActivate() {
<<<<<<< HEAD
        targets.clear();
        timer = 0;
        idleTicks = 0;
        doneTicks = 0;
        world = mc.world;

        Direction facing = mc.player.getHorizontalFacing();
        Direction right = facing.rotateYClockwise();
        BlockPos feet = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() + 0.5, mc.player.getZ());
        BlockPos base = feet.offset(facing, distance.get());
=======
        world = mc.world;
        facing = mc.player.getHorizontalFacing();
        right = facing.rotateYClockwise();
        crossHeight = height.get();
        crossArm = arm.get();
        standDistance = distance.get();
        step = crossArm * 2 + 1 + gap.get();

        built = 0;
        pressing = false;
        waitingForCobble = false;

        BlockPos feet = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() + 0.5, mc.player.getZ());
        base = feet.offset(facing, standDistance);
        startCross();

        String problem = checkSite();
        if (problem != null) {
            error(problem);
            toggle();
        }
    }

    @Override
    public void onDeactivate() {
        releaseKeys();
    }

    /** Siapkan daftar balok untuk salib di posisi {@code base}. */
    private void startCross() {
        targets.clear();
>>>>>>> main

        // Tiang, dari bawah ke atas
        for (int y = 0; y < crossHeight; y++) {
            targets.add(new Target(base.up(y), Direction.DOWN));
        }

        // Lengan, satu balok di bawah puncak, dari dalam ke luar
        BlockPos center = base.up(crossHeight - 2);
        for (int i = 1; i <= crossArm; i++) {
            targets.add(new Target(center.offset(right, i), right.getOpposite()));
            targets.add(new Target(center.offset(right.getOpposite(), i), right));
        }

        phase = Phase.BUILD;
        timer = 0;
        idleTicks = 0;
        doneTicks = 0;
        lastRemaining = targets.size();
    }

    /** @return alasan kenapa salib tidak bisa dibuat di sini, atau null kalau bisa */
    private String checkSite() {
        for (Target target : targets) {
            BlockState state = mc.world.getBlockState(target.pos());
            if (!state.isReplaceable() && !state.isOf(Blocks.COBBLESTONE)) {
                return "Tempatnya terhalang balok lain.";
            }
        }

        BlockState ground = mc.world.getBlockState(base.down());
        if (ground.isReplaceable() || BlockUtils.isClickable(ground.getBlock())) {
<<<<<<< HEAD
            error("Tidak ada tanah biasa di bawah salib.");
            toggle();
            return;
=======
            return "Tidak ada tanah biasa di bawah salib.";
>>>>>>> main
        }

        return null;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        // Pindah dimensi: posisi lama sudah tidak berlaku
        if (mc.world != world) {
            toggle();
            return;
        }

<<<<<<< HEAD
=======
        // Jeda selama kamu membuka peti, furnace, dsb.
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) {
            releaseKeys();
            return;
        }

        if (phase == Phase.BUILD) tickBuild();
        else tickWalk();
    }

    private void tickBuild() {
>>>>>>> main
        List<Target> remaining = targets.stream()
            .filter(t -> mc.world.getBlockState(t.pos()).isReplaceable())
            .toList();

        if (remaining.isEmpty()) {
            // Tunggu 1 detik, karena server bisa membatalkan balok yang sudah tampak terpasang
<<<<<<< HEAD
            if (++doneTicks >= 20) {
                info("Salib selesai.");
                toggle();
            }
            return;
        }
        doneTicks = 0;
=======
            if (++doneTicks >= 20) finishCross();
            return;
        }
        doneTicks = 0;

        FindItemResult cobble = InvUtils.findInHotbar(Items.COBBLESTONE);
        if (!cobble.found()) {
            waitForCobble();
            return;
        }
        waitingForCobble = false;
>>>>>>> main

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

        for (Target target : remaining) {
            if (place(target, cobble)) {
                timer = delay.get() - 1;
                return;
            }
        }
    }

    /** Ambil cobblestone dari inventory. Kalau benar-benar habis, tunggu tanpa mematikan modul. */
    private void waitForCobble() {
        FindItemResult stored = InvUtils.find(Items.COBBLESTONE);

        if (stored.found()) {
            if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) return;

            FindItemResult empty = InvUtils.find(ItemStack::isEmpty, 0, 8);
            int slot = empty.found() ? empty.slot() : mc.player.getInventory().getSelectedSlot();
            InvUtils.move().from(stored.slot()).toHotbar(slot);
        } else if (!waitingForCobble) {
            waitingForCobble = true;
            warning("Cobblestone habis. Ambil lagi untuk lanjut, atau matikan auto-salib.");
        }
    }

    private void finishCross() {
        built++;

        if (limit.get() > 0 && built >= limit.get()) {
            info("Selesai, " + built + " salib dibuat.");
            toggle();
            return;
        }
        info("Salib ke-" + built + " selesai, lanjut ke berikutnya.");

        BlockPos previousStand = base.offset(facing, -standDistance);
        base = base.offset(right, step);
        startCross();

        String problem = checkSite();
        if (problem == null && autoWalk.get() && !isPathSafe(previousStand)) {
            problem = "Jalan ke salib berikutnya terhalang atau tidak aman.";
        }
        if (problem != null) {
            error(problem + " Berhenti setelah " + built + " salib.");
            toggle();
            return;
        }

<<<<<<< HEAD
        for (Target target : remaining) {
            if (place(target, cobble)) {
                timer = delay.get() - 1;
                return;
            }
=======
        phase = Phase.WALK;
        walkTicks = 0;
        stuckTicks = 0;
        bestDistance = Double.MAX_VALUE;
    }

    /** Lantai harus rata dan bebas penghalang, lava, dan sejenisnya. */
    private boolean isPathSafe(BlockPos from) {
        for (int i = 1; i <= step; i++) {
            BlockPos feet = from.offset(right, i);

            BlockState ground = mc.world.getBlockState(feet.down());
            if (ground.getCollisionShape(mc.world, feet.down()).isEmpty()) return false;
            if (ground.isOf(Blocks.MAGMA_BLOCK) || ground.isOf(Blocks.CACTUS) || ground.isOf(Blocks.CAMPFIRE)
                || ground.isOf(Blocks.SOUL_CAMPFIRE)) return false;

            if (!isPassable(feet) || !isPassable(feet.up())) return false;
>>>>>>> main
        }

        return true;
    }

    private boolean isPassable(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) return false;
        if (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE) || state.isOf(Blocks.SWEET_BERRY_BUSH)
            || state.isOf(Blocks.POWDER_SNOW) || state.isOf(Blocks.COBWEB)) return false;

        // Karpet dan lapisan salju tipis masih bisa dilewati
        VoxelShape shape = state.getCollisionShape(mc.world, pos);
        return shape.isEmpty() || shape.getMax(Direction.Axis.Y) <= 0.25;
    }

    private void tickWalk() {
        Vec3d goal = Vec3d.ofBottomCenter(base.offset(facing, -standDistance));
        double dx = goal.x - mc.player.getX();
        double dz = goal.z - mc.player.getZ();
        double ahead = dx * facing.getOffsetX() + dz * facing.getOffsetZ();
        double side = dx * right.getOffsetX() + dz * right.getOffsetZ();

        if (!autoWalk.get()) {
            releaseKeys();
            if (Math.abs(ahead) <= 1 && Math.abs(side) <= 1) phase = Phase.BUILD;
            return;
        }

        if (Math.abs(mc.player.getY() - base.getY()) > 1.5) {
            error("Posisi naik atau turun terlalu jauh. Berhenti.");
            toggle();
            return;
        }

        if (Math.abs(ahead) <= 0.35 && Math.abs(side) <= 0.35) {
            releaseKeys();
            // Tunggu sampai benar-benar diam sebelum memasang
            if (mc.player.getVelocity().horizontalLengthSquared() < 0.001) phase = Phase.BUILD;
            return;
        }

        double remaining = Math.hypot(ahead, side);
        if (remaining < bestDistance - 0.1) {
            bestDistance = remaining;
            stuckTicks = 0;
        } else if (++stuckTicks > 60) {
            error("Karakter tidak bisa maju. Berhenti.");
            toggle();
            return;
        }

        walkTicks++;
        mc.player.setYaw(facing.getPositiveHorizontalDegrees());
        mc.options.rightKey.setPressed(shouldPress(side));
        mc.options.leftKey.setPressed(shouldPress(-side));
        mc.options.forwardKey.setPressed(shouldPress(ahead));
        mc.options.backKey.setPressed(shouldPress(-ahead));
        pressing = true;
    }

    /** Dekat tujuan, tombol ditekan selang-seling supaya tidak kebablasan. */
    private boolean shouldPress(double offset) {
        return offset > 0.35 && (offset > 1 || walkTicks % 2 == 0);
    }

    // Hanya lepas tombol yang ditekan modul ini, jangan ganggu saat kamu jalan sendiri
    private void releaseKeys() {
        if (!pressing) return;

        mc.options.rightKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        pressing = false;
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
