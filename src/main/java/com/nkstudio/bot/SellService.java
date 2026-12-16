package com.nkstudio.bot;

import com.nkstudio.NKstudio;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class SellService {

    private final NKstudio plugin;

    public SellService(NKstudio plugin) {
        this.plugin = plugin;
    }

    public void sell(Player bot) {
        var cfg = plugin.getConfig();
        String mode = cfg.getString("sell.mode", "command");

        if (mode.equalsIgnoreCase("command")) {
            int before = countItems(bot);
            String cmd = cfg.getString("sell.command", "apx sell");
            boolean ok = false;
            try {
                ok = Bukkit.dispatchCommand(bot, cmd);
            } catch (Exception ex) {
                plugin.getLogger().warning("Sell command failed for " + bot.getName() + ": " + ex.getMessage());
            }
            if (ok && countItems(bot) < before) return;
            if (!cfg.getBoolean("sell.fallback-internal", true)) return;
        }
        sellInternal(bot);
    }

    private void sellInternal(Player bot) {
        ConfigurationSection prices = plugin.getConfig().getConfigurationSection("sell.prices");
        if (prices == null) return;
        double total = 0;
        ItemStack[] contents = bot.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType() == Material.AIR) continue;
            double price = prices.getDouble(it.getType().name(), -1);
            if (price < 0) continue;
            total += price * it.getAmount();
            bot.getInventory().setItem(i, null);
        }
        if (total > 0 && plugin.economy() != null) {
            plugin.economy().depositPlayer(bot, total);
        }
    }

    private int countItems(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() != Material.AIR) n += it.getAmount();
        }
        return n;
    }
}
