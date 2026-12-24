package com.example.salib;

import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import javax.management.ObjectName;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

/** Diagnosa sementara. */
public class SalibProbeTest implements FabricClientGameTest {
    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        context = ctx;
        context.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(2);
            mc.options.getSimulationDistance().setValue(5);
        });

        // Pembanding: dunia yang sama sekali tidak memakai addon
        WeakReference<Object> control;
        try (TestSingleplayerContext sp = context.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            context.waitTicks(100);
            control = context.computeOnClient(mc -> new WeakReference<Object>(mc.world));
        }
        System.out.println("PROBE tanpa-addon dunia-lama-masih-ada=" + survives(control));

        WeakReference<Object> used;
        try (TestSingleplayerContext sp = context.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("difficulty peaceful");
            sp.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
            sp.getServer().runCommand("item replace entity @p hotbar.0 with cobblestone 64");
            for (int i = 0; i < 5; i++) sp.getServer().runCommand("item replace entity @p inventory." + i + " with cobblestone 64");
            context.waitTicks(40);
            start();

            int last = 0, stale = 0;
            while (stale < 400 && (boolean) context.computeOnClient(mc -> module().isActive())) {
                context.waitTicks(20);
                int built = (int) field("built");
                if (built == last) stale += 20;
                else stale = 0;
                last = built;
            }
            dump("akhir");
            used = context.computeOnClient(mc -> new WeakReference<Object>(mc.world));
        }
        System.out.println("PROBE pakai-addon dunia-lama-masih-ada=" + survives(used));
    }

    @SuppressWarnings("unchecked")
    private void start() {
        context.runOnClient(mc -> {
            mc.player.getInventory().setSelectedSlot(0);
            AutoSalib module = module();
            ((Setting<Integer>) module.settings.get("delay")).set(1);
            ((Setting<Integer>) module.settings.get("jumlah-salib")).set(40);
            module.enable();
        });
    }

    private void dump(String label) {
        for (String name : new String[] { "built", "phase", "base", "facing", "idleTicks", "doneTicks", "lastRemaining",
            "waitingForCobble", "walkTicks", "stuckTicks", "bestDistance", "pressing", "timer" }) {
            System.out.println("PROBE " + label + " " + name + "=" + field(name));
        }
        String state = context.computeOnClient(mc -> {
            StringBuilder inv = new StringBuilder();
            for (int i = 0; i < mc.player.getInventory().size(); i++) {
                if (!mc.player.getInventory().getStack(i).isEmpty()) inv.append(i).append(':').append(mc.player.getInventory().getStack(i)).append(' ');
            }
            return "aktif=" + module().isActive()
                + " pos=" + mc.player.getX() + "," + mc.player.getY() + "," + mc.player.getZ()
                + " kecepatan=" + mc.player.getVelocity()
                + " slot=" + mc.player.getInventory().getSelectedSlot()
                + " kursor=" + mc.player.currentScreenHandler.getCursorStack()
                + " layar=" + mc.currentScreen
                + " handlerSendiri=" + (mc.player.currentScreenHandler == mc.player.playerScreenHandler)
                + " inventory=" + inv;
        });
        System.out.println("PROBE " + label + " " + state);
    }

    private Object field(String name) {
        return context.computeOnClient(mc -> {
            try {
                Field field = AutoSalib.class.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(module());
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
    }

    private AutoSalib module() {
        return Modules.get().get(AutoSalib.class);
    }

    private boolean survives(WeakReference<Object> ref) {
        for (int i = 0; i < 6 && ref.get() != null; i++) {
            context.waitTicks(20);
            try {
                ManagementFactory.getPlatformMBeanServer().invoke(
                    new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
                    new Object[] { new String[0] }, new String[] { String[].class.getName() });
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        return ref.get() != null;
    }
}
