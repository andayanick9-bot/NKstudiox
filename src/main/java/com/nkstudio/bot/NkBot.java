package com.nkstudio.bot;

import com.nkstudio.NKstudio;
import com.nkstudio.nms.FakePlayerFactory;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public final class NkBot {

    public enum Task { IDLE, MINE, GRIND, PVP }

    private final NKstudio plugin;
    private final Player player;
    private final Location home;
    private final Random random = new Random();
    private final Set<Block> ignored = new HashSet<>();

    private Task task;
    private String pvpTarget;
    private BukkitTask loop;
    private long tick;
    private long lastAttack;
    private Block current;
    private int stuck;
    private Location wander;
    private long wanderUntil;

    public NkBot(NKstudio plugin, Player player, Task task, Location home) {
        this.plugin = plugin;
        this.player = player;
        this.task = task;
        this.home = home.clone();
    }

    public void start() {
        // Ibalik ang bot sa tamang lugar pagkatapos ng join/spawn plugins
        Bukkit.getScheduler().runTaskLater(plugin, this::goHome, 5L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            goHome();
            equipTool();
            FakePlayerFactory.setPing(player, randomPing());
        }, 25L);
        loop = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 30L, 2L);
    }

    public void stop() {
        if (loop != null) loop.cancel();
        FakePlayerFactory.remove(player);
    }

    public Player player() { return player; }
    public Task task() { return task; }

    public void setTask(Task task, String pvpTarget) {
        this.task = task;
        this.pvpTarget = pvpTarget;
        this.current = null;
        this.stuck = 0;
        ignored.clear();
    }

    private void goHome() {
        if (player.isOnline()) player.teleport(home);
    }

    private int randomPing() {
        return 20 + random.nextInt(60);
    }

    private void run() {
        if (!player.isOnline() || player.isDead()) return;
        tick += 2;
        if (tick % 200 == 0) FakePlayerFactory.setPing(player, randomPing());
        switch (task) {
            case MINE -> doMine(false);
            case GRIND -> doMine(true);
            case PVP -> doPvp();
            case IDLE -> { }
        }
    }

    private void doMine(boolean autoSell) {
        int sellAt = plugin.getConfig().getInt("grind.sell-at-slots", 30);
        if (autoSell && usedSlots() >= sellAt) {
            plugin.sell().sell(player);
            return;
        }

        if (current == null || current.getType() == Material.AIR || ignored.contains(current)) {
            current = findBlock();
            stuck = 0;
        }
        if (current == null) {
            doWander();
            return;
        }

        Location target = current.getLocation().add(0.5, 0.5, 0.5);
        face(target);
        double dist = player.getEyeLocation().distance(target);

        if (dist > 4.5) {
            moveToward(target, 0.28);
            if (++stuck > 120) {
                ignored.add(current);
                current = null;
                if (ignored.size() > 50) ignored.clear();
            }
            return;
        }
        if (tick % 6 == 0) breakBlock(current);
    }

    private Block findBlock() {
        int r = plugin.getConfig().getInt("mine.radius", 6);
        Set<Material> mats = plugin.mineSet();
        Block base = player.getLocation().getBlock();
        Block best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    Block b = base.getRelative(dx, dy, dz);
                    if (!mats.contains(b.getType()) || ignored.contains(b)) continue;
                    double score = dx * dx + dy * dy + dz * dz;
                    if (b.getType().name().endsWith("_ORE")) score -= 40;
                    if (score < bestScore) { bestScore = score; best = b; }
                }
            }
        }
        return best;
    }

    private void breakBlock(Block b) {
        BlockBreakEvent event = new BlockBreakEvent(b, player);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            ignored.add(b);
            current = null;
            return;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        Collection<ItemStack> drops = b.getDrops(tool, player);
        b.setType(Material.AIR);
        player.swingMainHand();
        for (ItemStack left : player.getInventory().addItem(drops.toArray(new ItemStack[0])).values()) {
            b.getWorld().dropItemNaturally(b.getLocation(), left);
        }
        current = null;
    }

    private void doWander() {
        if (wander == null || tick > wanderUntil || player.getLocation().distanceSquared(wander) < 1.5) {
            Location l = player.getLocation();
            wander = l.clone().add(random.nextInt(13) - 6, 0, random.nextInt(13) - 6);
            wanderUntil = tick + 80;
        }
        face(wander);
        moveToward(wander, 0.25);
    }

    private void doPvp() {
        Player target = pickTarget();
        if (target == null) return;
        Location tl = target.getLocation();
        face(tl.clone().add(0, 1, 0));
        double dist = player.getLocation().distance(tl);
        if (dist > 2.8) {
            moveToward(tl, 0.32);
            return;
        }
        long delay = plugin.getConfig().getLong("pvp.attack-delay-ticks", 12);
        if (tick - lastAttack >= delay) {
            lastAttack = tick;
            player.swingMainHand();
            target.damage(plugin.getConfig().getDouble("pvp.damage", 6.0), player);
        }
    }

    private Player pickTarget() {
        double range = plugin.getConfig().getDouble("pvp.range", 20.0);
        if (pvpTarget != null) {
            Player p = Bukkit.getPlayerExact(pvpTarget);
            return valid(p, range) ? p : null;
        }
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : player.getWorld().getPlayers()) {
            if (!valid(p, range)) continue;
            double d = p.getLocation().distanceSquared(player.getLocation());
            if (d < bestD) { bestD = d; best = p; }
        }
        return best;
    }

    private boolean valid(Player p, double range) {
        if (p == null || !p.isOnline() || p.isDead()) return false;
        if (p.equals(player) || plugin.bots().isBot(p)) return false;
        if (p.hasPermission("nkstudio.bypass")) return false;
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return false;
        if (!p.getWorld().equals(player.getWorld())) return false;
        return p.getLocation().distance(player.getLocation()) <= range;
    }

    private void face(Location target) {
        Location l = player.getLocation();
        Vector dir = target.toVector().subtract(player.getEyeLocation().toVector());
        if (dir.lengthSquared() < 0.0001) return;
        l.setDirection(dir);
        player.setRotation(l.getYaw(), l.getPitch());
    }

    private void moveToward(Location target, double speed) {
        Location cur = player.getLocation();
        Vector dir = target.toVector().subtract(cur.toVector());
        dir.setY(0);
        if (dir.lengthSquared() < 0.01) return;
        dir.normalize().multiply(speed);

        Location next = cur.clone().add(dir);
        if (next.getBlock().getType().isSolid()) {
            next.add(0, 1, 0);
            if (next.getBlock().getType().isSolid()
                    || next.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
                return;
            }
        }
        int fall = 0;
        while (fall < 4 && !next.clone().add(0, -1, 0).getBlock().getType().isSolid()) {
            next.add(0, -1, 0);
            fall++;
        }
        next.setYaw(cur.getYaw());
        next.setPitch(cur.getPitch());
        player.teleport(next);
    }

    private int usedSlots() {
        int n = 0;
        for (ItemStack it : player.getInventory().getStorageContents()) {
            if (it != null && it.getType() != Material.AIR) n++;
        }
        return n;
    }

    private void equipTool() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("bot.tool", "DIAMOND_PICKAXE"));
        if (m == null) m = Material.DIAMOND_PICKAXE;
        ItemStack pick = new ItemStack(m);
        ItemMeta meta = pick.getItemMeta();
        if (meta != null) { meta.setUnbreakable(true); pick.setItemMeta(meta); }
        player.getInventory().setItemInMainHand(pick);
    }
}
