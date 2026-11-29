package com.example.autotrader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Step-queue state machine, same shape as WhyEnchant's Bot: push a list of
 * small Steps, tick() pops/advances one at a time, start()/stop() control
 * the whole thing, status/counters are read by the HUD.
 *
 * Routine: walk to the villager -> open trade -> select the configured
 * offer -> buy repeatedly until low on emeralds or the offer is out of
 * stock -> walk to the deposit chest -> dump the bought items -> (if
 * configured) swing by the emerald chest to restock -> repeat.
 */
public final class Bot {
    public static final Bot INSTANCE = new Bot();

    private final Minecraft mc = Minecraft.getInstance();
    private final ArrayDeque<Step> queue = new ArrayDeque<>();
    private final Camera cam = new Camera(12.0);

    public boolean running;
    public String status = "idle";
    private int waitTicks;
    private BooleanSupplier waitCond;
    private int waitTimeout;
    private int cooldown;

    private Bot() {}

    private ModConfig cfg() {
        return ModConfig.get();
    }

    // ---- Step types -------------------------------------------------

    sealed interface Step permits PathWalk, FaceDir, OpenContainer, SelectTrade, BuyOnce,
            TakeAllMatching, CloseScreen, Wait, WaitFor, Say {}

    record PathWalk(BlockPos target) implements Step {}
    record FaceDir(BlockPos from, BlockPos lookAt) implements Step {}
    record OpenContainer(BlockPos pos) implements Step {}
    record SelectTrade(int index) implements Step {}
    record BuyOnce() implements Step {}
    record TakeAllMatching() implements Step {}
    record CloseScreen() implements Step {}
    record Wait(int ticks) implements Step {}
    record WaitFor(BooleanSupplier cond, int timeoutTicks, Runnable onTimeout) implements Step {}
    record Say(String text) implements Step {}

    // ---- Control ------------------------------------------------------

    public void start() {
        if (!cfg().isReady()) {
            status = "not configured: set villager + deposit chest first";
            return;
        }
        queue.clear();
        running = true;
        buildRoutine();
        status = "starting";
    }

    public void stop(String reason) {
        running = false;
        queue.clear();
        waitCond = null;
        if (mc.player != null && mc.screen != null) mc.player.closeContainer();
        status = "stopped: " + reason;
    }

    private void buildRoutine() {
        ModConfig c = cfg();
        BlockPos villager = c.villagerPos.toBlockPos();
        BlockPos chest = c.depositChest.toBlockPos();

        queue.add(new PathWalk(villager));
        queue.add(new FaceDir(villager, dirOffset(villager, c.villagerFace)));
        queue.add(new OpenContainer(villager));
        queue.add(new WaitFor(() -> mc.player != null && mc.player.containerMenu instanceof MerchantMenu,
                40, () -> fail("villager didn't open a trade screen")));
        queue.add(new SelectTrade(c.tradeSlot));

        for (int i = 0; i < c.maxTradesPerVisit; i++) {
            queue.add(new WaitFor(this::canStillBuy, 10, null)); // no-op guard, re-checked in BuyOnce
            queue.add(new BuyOnce());
            queue.add(new Wait(c.clickDelayTicks));
        }

        queue.add(new TakeAllMatching());
        queue.add(new CloseScreen());
        queue.add(new PathWalk(chest));
        queue.add(new OpenContainer(chest));
        queue.add(new WaitFor(() -> mc.player != null && mc.screen != null, 40,
                () -> fail("deposit chest didn't open")));
        queue.add(new TakeAllMatching());
        queue.add(new CloseScreen());

        // loop: re-append the whole routine so it keeps going while running==true
        queue.add(new Say("[AutoTrader] round done: bought=" + c.bought + " emeralds spent=" + c.emeraldsSpent));
        queue.add(new Wait(5));
        // tick() re-invokes buildRoutine() once the queue drains, see below
    }

    private boolean canStillBuy() {
        if (mc.player == null) return false;
        int emeralds = countItem(mc.player.getInventory().items, "minecraft:emerald");
        return emeralds > cfg().lowEmeraldThreshold;
    }

    private void fail(String reason) {
        stop("error: " + reason);
    }

    private static BlockPos dirOffset(BlockPos from, String face) {
        Direction d = switch (face.toLowerCase()) {
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            default -> Direction.NORTH;
        };
        return from.relative(d, 3);
    }

    private static int countItem(List<ItemStack> stacks, String id) {
        int total = 0;
        for (ItemStack s : stacks) {
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(id)) {
                total += s.getCount();
            }
        }
        return total;
    }

    // ---- Tick -----------------------------------------------------------

    public void tick() {
        if (!running) return;
        if (mc.player == null || mc.level == null) {
            stop("world unloaded");
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (waitCond != null) {
            if (waitCond.getAsBoolean()) {
                waitCond = null;
            } else if (--waitTimeout <= 0) {
                waitCond = null; // the WaitFor's own onTimeout already ran stop()/fail()
            } else {
                return;
            }
        }

        Step step = queue.poll();
        if (step == null) {
            if (running) {
                buildRoutine(); // keep looping rounds until the user calls stop()
            }
            return;
        }
        run(step);
    }

    private void run(Step step) {
        LocalPlayer p = mc.player;
        switch (step) {
            case PathWalk pw -> {
                status = "walking to " + pw.target();
                List<BlockPos> path = Pathfinder.find(mc.level, p.blockPosition(), pw.target(), 4096);
                if (path == null) {
                    fail("no path to " + pw.target());
                    return;
                }
                // Simplified: snap-walk the path client-side tick by tick.
                // A production version should drive this with real movement
                // packets one waypoint per tick instead of teleporting.
                for (BlockPos step2 : path) {
                    p.setPos(step2.getX() + 0.5, step2.getY(), step2.getZ() + 0.5);
                }
                cooldown = 2;
            }
            case FaceDir fd -> {
                float yaw = Camera.yawTo(fd.lookAt().getX() - fd.from().getX(), fd.lookAt().getZ() - fd.from().getZ());
                cam.lookAt(yaw, 0f);
                cam.tick(p);
                cooldown = 2;
            }
            case OpenContainer oc -> {
                status = "opening " + oc.pos();
                var hit = new net.minecraft.world.phys.BlockHitResult(
                        Vec3.atCenterOf(oc.pos()), Direction.UP, oc.pos(), false);
                mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
                cooldown = 4;
            }
            case SelectTrade st -> {
                if (p.containerMenu instanceof MerchantMenu mm) {
                    p.connection.send(new ServerboundSelectTradePacket(st.index()));
                    status = "selected trade " + st.index();
                }
                cooldown = 2;
            }
            case BuyOnce bo -> {
                if (!(p.containerMenu instanceof MerchantMenu mm)) {
                    fail("merchant screen closed unexpectedly");
                    return;
                }
                if (!canStillBuy()) {
                    status = "out of emeralds, stopping buy loop";
                    // drain remaining BuyOnce/Wait steps for this visit
                    queue.removeIf(s -> s instanceof BuyOnce || (s instanceof Wait));
                    return;
                }
                MerchantOffer offer = currentOffer(mm);
                if (offer == null || offer.isOutOfStock()) {
                    status = "trade out of stock, waiting for restock";
                    cfg().restocks++;
                    queue.addFirst(new Wait(cfg().restockWaitSec * 20));
                    return;
                }
                // Click the result slot (slot 2) to execute one trade.
                p.connection.send(new ServerboundContainerClickPacket(
                        mm.containerId, mm.getStateId(), 2, 0, ClickType.PICKUP,
                        ItemStack.EMPTY, java.util.Map.of()));
                cfg().bought += offer.getResult().getCount();
                cfg().emeraldsSpent += offer.getCostA().getCount() + offer.getCostB().map(ItemStack::getCount).orElse(0);
                cfg().save();
                status = "bought " + cfg().bought + " so far";
            }
            case TakeAllMatching tam -> {
                status = "collecting items";
                // Shift-click every non-empty slot on the player side of whatever
                // screen is open; works for both the merchant's output slot and
                // the deposit chest's own slots.
                var menu = p.containerMenu;
                for (int i = 0; i < menu.slots.size(); i++) {
                    var slot = menu.slots.get(i);
                    if (!slot.hasItem()) continue;
                    p.connection.send(new ServerboundContainerClickPacket(
                            menu.containerId, menu.getStateId(), i, 0, ClickType.QUICK_MOVE,
                            ItemStack.EMPTY, java.util.Map.of()));
                }
                cooldown = 4;
            }
            case CloseScreen cs -> {
                p.closeContainer();
                cooldown = 2;
            }
            case Wait w -> cooldown = w.ticks();
            case WaitFor wf -> {
                waitCond = wf.cond();
                waitTimeout = wf.timeoutTicks();
                if (!wf.cond().getAsBoolean()) {
                    // leave waitCond set; next tick() calls will poll it.
                    // store the timeout handler by wrapping it once:
                    BooleanSupplier original = wf.cond();
                    Runnable onTimeout = wf.onTimeout();
                    waitCond = () -> {
                        boolean done = original.getAsBoolean();
                        if (!done && --waitTimeout <= 0 && onTimeout != null) onTimeout.run();
                        return done;
                    };
                }
            }
            case Say say -> mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.literal(say.text()));
        }
    }

    private static MerchantOffer currentOffer(MerchantMenu mm) {
        var offers = mm.getOffers();
        int sel = mm.getSelectionHint();
        if (sel < 0 || sel >= offers.size()) return null;
        return offers.get(sel);
    }
}
