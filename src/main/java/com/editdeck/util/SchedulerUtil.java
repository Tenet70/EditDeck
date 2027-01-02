package com.editdeck.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.TimeUnit;

/**
 * Lightweight, zero-dependency Folia / Paper / Spigot scheduler wrapper.
 * Detects Folia at runtime and routes tasks to the appropriate region, entity,
 * global-region, or async scheduler.
 */
public final class SchedulerUtil {

    private static final boolean FOLIA = detectFolia();

    private SchedulerUtil() {
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public static boolean isFolia() {
        return FOLIA;
    }

    /**
     * Returns a human-readable platform name for logging and proxy status reports.
     */
    public static String getPlatformName() {
        if (FOLIA) {
            return "Folia";
        }
        try {
            Class.forName("io.papermc.paper.configuration.GlobalConfiguration");
            return "Paper";
        } catch (ClassNotFoundException ignored) {
            return "Spigot";
        }
    }

    @FunctionalInterface
    public interface TaskHandle {
        void cancel();
    }

    public static TaskHandle runGlobal(Plugin plugin, Runnable task) {
        if (FOLIA) {
            ScheduledTask st = Bukkit.getGlobalRegionScheduler().run(plugin, t -> task.run());
            return st::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTask(plugin, task);
        return bt::cancel;
    }

    public static TaskHandle runGlobalLater(Plugin plugin, Runnable task, long delayTicks) {
        long delay = Math.max(1L, delayTicks);
        if (FOLIA) {
            ScheduledTask st = Bukkit.getGlobalRegionScheduler().runDelayed(plugin, t -> task.run(), delay);
            return st::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
        return bt::cancel;
    }

    public static TaskHandle runGlobalTimer(Plugin plugin, Runnable task, long delayTicks, long periodTicks) {
        long delay = Math.max(1L, delayTicks);
        long period = Math.max(1L, periodTicks);
        if (FOLIA) {
            ScheduledTask st = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> task.run(), delay, period);
            return st::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTaskTimer(plugin, task, delayTicks, period);
        return bt::cancel;
    }

    public static TaskHandle runAsync(Plugin plugin, Runnable task) {
        if (FOLIA) {
            ScheduledTask st = Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
            return st::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
        return bt::cancel;
    }

    public static TaskHandle runAsyncLater(Plugin plugin, Runnable task, long delay, TimeUnit unit) {
        if (FOLIA) {
            ScheduledTask st = Bukkit.getAsyncScheduler().runDelayed(plugin, t -> task.run(), Math.max(1L, delay), unit);
            return st::cancel;
        }
        long ticks = Math.max(1L, unit.toMillis(delay) / 50L);
        BukkitTask bt = Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, task, ticks);
        return bt::cancel;
    }

    public static TaskHandle runEntity(Plugin plugin, Entity entity, Runnable task) {
        if (FOLIA) {
            ScheduledTask st = entity.getScheduler().run(plugin, t -> task.run(), null);
            return st != null ? st::cancel : () -> {};
        }
        BukkitTask bt = Bukkit.getScheduler().runTask(plugin, task);
        return bt::cancel;
    }

    public static TaskHandle runEntityLater(Plugin plugin, Entity entity, Runnable task, long delayTicks) {
        long delay = Math.max(1L, delayTicks);
        if (FOLIA) {
            ScheduledTask st = entity.getScheduler().runDelayed(plugin, t -> task.run(), null, delay);
            return st != null ? st::cancel : () -> {};
        }
        BukkitTask bt = Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
        return bt::cancel;
    }

    public static TaskHandle runRegion(Plugin plugin, Location location, Runnable task) {
        if (FOLIA) {
            ScheduledTask st = Bukkit.getRegionScheduler().run(plugin, location, t -> task.run());
            return st::cancel;
        }
        BukkitTask bt = Bukkit.getScheduler().runTask(plugin, task);
        return bt::cancel;
    }
}
