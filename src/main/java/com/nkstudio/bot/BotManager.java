package com.nkstudio.bot;

import com.nkstudio.NKstudio;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;

public final class BotManager {

    private final NKstudio plugin;
    private final Map<String, NkBot> bots = new LinkedHashMap<>();
    private final File dataFile;

    public BotManager(NKstudio plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "bots.yml");
    }

    public String spawn(String name, Location loc, NkBot.Task task) {
        if (!name.matches("[A-Za-z0-9_]{3,16}")) return "Invalid name (3-16 letters/numbers/_).";
        String key = name.toLowerCase();
        if (bots.containsKey(key)) return "May bot na may ganyang pangalan.";
        if (bots.size() >= plugin.getConfig().getInt("max-bots", 20)) return "Max bots reached.";
        if (Bukkit.getPlayerExact(name) != null) return "Ginagamit ng ibang player ang pangalan na yan.";

        Player p;
        try {
            p = com.nkstudio.nms.FakePlayerFactory.spawn(name, loc);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Failed to spawn bot " + name, t);
            return "Failed: " + t.getClass().getSimpleName() + " (tingnan ang console)";
        }
        NkBot bot = new NkBot(plugin, p, task, loc);
        bot.start();
        bots.put(key, bot);
        save();
        return null;
    }

    public boolean remove(String name) {
        NkBot bot = bots.remove(name.toLowerCase());
        if (bot == null) return false;
        bot.stop();
        save();
        return true;
    }

    public void removeAll() {
        for (NkBot b : new ArrayList<>(bots.values())) b.stop();
        bots.clear();
        save();
    }

    public void shutdown() {
        save();
        for (NkBot b : new ArrayList<>(bots.values())) b.stop();
        bots.clear();
    }

    public NkBot get(String name) { return bots.get(name.toLowerCase()); }
    public Iterable<NkBot> all() { return bots.values(); }
    public int size() { return bots.size(); }

    public boolean isBot(Player p) {
        for (NkBot b : bots.values()) if (b.player().getUniqueId().equals(p.getUniqueId())) return true;
        return false;
    }

    public java.util.Set<String> names() {
        java.util.Set<String> s = new java.util.LinkedHashSet<>();
        for (NkBot b : bots.values()) s.add(b.player().getName());
        return s;
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (NkBot b : bots.values()) {
            Location l = b.player().getLocation();
            String path = "bots." + b.player().getName();
            y.set(path + ".world", l.getWorld().getName());
            y.set(path + ".x", l.getX());
            y.set(path + ".y", l.getY());
            y.set(path + ".z", l.getZ());
            y.set(path + ".task", b.task().name());
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save bots.yml", e);
        }
    }

    public void restoreSaved() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection sec = y.getConfigurationSection("bots");
        if (sec != null) {
            for (String name : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(name);
                if (s == null) continue;
                World w = Bukkit.getWorld(s.getString("world", ""));
                if (w == null) continue;
                Location loc = new Location(w, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"));
                NkBot.Task t;
                try { t = NkBot.Task.valueOf(s.getString("task", "IDLE")); }
                catch (IllegalArgumentException e) { t = NkBot.Task.IDLE; }
                String err = spawn(name, loc, t);
                if (err != null) plugin.getLogger().warning("Restore " + name + ": " + err);
            }
        }
        if (bots.isEmpty() && plugin.getConfig().getBoolean("keepalive.enabled", true)) {
            World w = Bukkit.getWorlds().get(0);
            String err = spawn(plugin.getConfig().getString("keepalive.name", "NKBot"),
                    w.getSpawnLocation(), NkBot.Task.IDLE);
            if (err != null) plugin.getLogger().warning("Keep-alive bot: " + err);
        }
    }
}
