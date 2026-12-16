package com.nkstudio;

import com.nkstudio.bot.BotCommand;
import com.nkstudio.bot.BotManager;
import com.nkstudio.bot.SellService;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumSet;
import java.util.Set;

public final class NKstudio extends JavaPlugin implements Listener {

    private BotManager bots;
    private SellService sell;
    private Economy economy;
    private Set<Material> mineSet = EnumSet.noneOf(Material.class);

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadMineSet();
        setupEconomy();

        sell = new SellService(this);
        bots = new BotManager(this);

        BotCommand cmd = new BotCommand(this);
        getCommand("nkbot").setExecutor(cmd);
        getCommand("nkbot").setTabCompleter(cmd);
        Bukkit.getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskLater(this, bots::restoreSaved, 40L);
    }

    @Override
    public void onDisable() {
        if (bots != null) bots.shutdown();
    }

    public void reload() {
        reloadConfig();
        loadMineSet();
    }

    private void loadMineSet() {
        mineSet = EnumSet.noneOf(Material.class);
        for (String s : getConfig().getStringList("mine.materials")) {
            Material m = Material.matchMaterial(s);
            if (m != null) mineSet.add(m);
            else getLogger().warning("Unknown material in mine.materials: " + s);
        }
    }

    private void setupEconomy() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) economy = rsp.getProvider();
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!bots.isBot(p)) return;
        e.setKeepInventory(true);
        e.getDrops().clear();
        e.setKeepLevel(true);
        e.setDroppedExp(0);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline() && p.isDead()) p.spigot().respawn();
        }, 20L);
    }

    public BotManager bots() { return bots; }
    public SellService sell() { return sell; }
    public Economy economy() { return economy; }
    public Set<Material> mineSet() { return mineSet; }
          }
