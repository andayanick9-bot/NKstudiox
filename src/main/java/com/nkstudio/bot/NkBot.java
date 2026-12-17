package com.nkstudio.bot;

import com.nkstudio.NKstudio;
import com.nkstudio.nms.FakePlayerFactory;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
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
    private long lastSell;
    private Block current;
    private int stuck;
    private Location wander;
    private long wanderUntil;

    // input ng bawat tick
    private float forward;
    private boolean jump;
    private boolean sprint;
    private boolean sprinting;

    public NkBot(NKstudio plugin, Player player, Task task, Location home) {
        this.plugin = plugin;
        this.player = player;
        this.task = task;
        this.home = home.clone();
    }

    public void start() {
        player.setGameMode(GameMode.SURVIVAL);
        Bukkit.getScheduler().runTaskLater(plugin, this::goHome, 5L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            player.setGameMode(GameMode.SURVIVAL);
            goHome();
            equipGear();
            FakePlayerFactory.setPing(player, randomPing());
        }, 25L);
        loop = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 30L, 1L);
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

    // ---------------------------------------------------------------- main loop

    private void run() {
        if (!player.isOnline() || player.isDead()) return;
        tick++;
        forward = 0f;
        jump = false;
        sprint = false;

        if (tick % 200 == 0) FakePlayerFactory.setPing(player, randomPing());
        if (tick % 100 == 0) {
            player.setFoodLevel(20);
            player.setSaturation(20f);
        }

        switch (task) {
            case MINE -> doMine(false);
            case GRIND -> doMine(true);
            case PVP -> doPvp();
            case IDLE -> { }
        }

        boolean wantSprint = sprint && forward > 0;
        if (wantSprint != sprinting) {
            sprinting = wantSprint;
            player.setSprinting(wantSprint);
        }
        FakePlayerFactory.drive(player, forward, jump, tick);
    }

    // ---------------------------------------------------------------- mining

    private void doMine(boolean autoSell) {
        int sellAt = plugin.getConfig().getInt("grind.sell-at-slots", 30);
        if (autoSell && usedSlots() >= sellAt) {
            if (tick - lastSell > 100) {
                lastSell = tick;
                plugin.sell().sell(player);
            }
            return;
        }

        // ipagtanggol ang sarili laban sa mobs
        if (plugin.getConfig().getBoolean("combat.defend", true)) {
            LivingEntity mob = nearestHostile(6);
            if (mob != null) {
                fight(mob, false);
                return;
            }
        }
        selectSlot(0);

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

        if (dist > 4.2) {
            walkTo();
            if (++stuck > 240) {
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
                    boolean ore = b.getType().name().endsWith("_ORE");
                    // huwag maghukay pababa sa sariling paa maliban kung ore
                    if (!ore && dy < 0) continue;
                    double score = dx * dx + dy * dy + dz * dz;
                    if (ore) score -= 40;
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
        selectSlot(0);
        Location l = player.getLocation();
        if (wander == null || tick > wanderUntil || horizontal(l, wander) < 1.5) {
            wander = l.clone().add(random.nextInt(15) - 7, 0, random.nextInt(15) - 7);
            wanderUntil = tick + 120;
        }
        face(wander);
        walkTo();
    }

    // ---------------------------------------------------------------- combat

    private void doPvp() {
        Player target = pickTarget();
        if (target != null) {
            fight(target, true);
            return;
        }
        double mobRange = plugin.getConfig().getDouble("combat.mob-range", 16.0);
        LivingEntity mob = nearestHostile(mobRange);
        if (mob != null) {
            fight(mob, true);
            return;
        }
        doWander();
    }

    private void fight(LivingEntity target, boolean chase) {
        Location tl = target.getLocation();
        face(tl.clone().add(0, target.getHeight() * 0.6, 0));
        selectSlot(1);
        double dist = player.getLocation().distance(tl);
        if (dist > 2.9) {
            walkTo();
            sprint = chase;
            return;
        }
        long delay = plugin.getConfig().getLong("pvp.attack-delay-ticks", 13);
        if (tick - lastAttack >= delay) {
            lastAttack = tick;
            player.swingMainHand();
            player.attack(target);
        }
    }

    private LivingEntity nearestHostile(double r) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : player.getNearbyEntities(r, r, r)) {
            if (!(e instanceof Enemy) || !(e instanceof LivingEntity le) || le.isDead()) continue;
            double d = e.getLocation().distanceSquared(player.getLocation());
            if (d < bestD) { bestD = d; best = le; }
        }
        return best;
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

    // ---------------------------------------------------------------- movement

    private void face(Location target) {
        Location l = player.getLocation();
        Vector dir = target.toVector().subtract(player.getEyeLocation().toVector());
        if (dir.lengthSquared() < 0.0001) return;
        l.setDirection(dir);
        player.setRotation(l.getYaw(), l.getPitch());
    }

    /** Maglakad pasulong (sa direksyon ng tingin). Tatalon kung may harang. */
    private void walkTo() {
        forward = 0.98f;
        Location cur = player.getLocation();
        Vector dir = cur.getDirection().setY(0);
        if (dir.lengthSquared() > 0.0001) {
            dir.normalize();
            Block ahead = cur.clone().add(dir.multiply(0.9)).getBlock();
            if (ahead.getType().isSolid()) {
                Block up1 = ahead.getRelative(0, 1, 0);
                Block up2 = ahead.getRelative(0, 2, 0);
                if (!up1.getType().isSolid() && !up2.getType().isSolid()) jump = true;
            }
        }
        if (player.isInWater()) jump = true;
    }

    private double horizontal(Location a, Location b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---------------------------------------------------------------- inventory

    private int usedSlots() {
        int n = 0;
        for (ItemStack it : player.getInventory().getStorageContents()) {
            if (it != null && it.getType() != Material.AIR) n++;
        }
        return n;
    }

    private void selectSlot(int slot) {
        PlayerInventory inv = player.getInventory();
        if (inv.getHeldItemSlot() != slot) inv.setHeldItemSlot(slot);
    }

    private ItemStack item(String name, Material fallback) {
        Material m = Material.matchMaterial(name == null ? "" : name);
        if (m == null) m = fallback;
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) { meta.setUnbreakable(true); it.setItemMeta(meta); }
        return it;
    }

    private void equipGear() {
        var cfg = plugin.getConfig();
        PlayerInventory inv = player.getInventory();
        inv.setItem(0, item(cfg.getString("bot.tool", "DIAMOND_PICKAXE"), Material.DIAMOND_PICKAXE));
        inv.setItem(1, item(cfg.getString("bot.sword", "DIAMOND_SWORD"), Material.DIAMOND_SWORD));
        if (cfg.getBoolean("bot.armor", true)) {
            inv.setHelmet(item("IRON_HELMET", Material.IRON_HELMET));
            inv.setChestplate(item("IRON_CHESTPLATE", Material.IRON_CHESTPLATE));
            inv.setLeggings(item("IRON_LEGGINGS", Material.IRON_LEGGINGS));
            inv.setBoots(item("IRON_BOOTS", Material.IRON_BOOTS));
        }
        inv.setHeldItemSlot(0);
    }
}
