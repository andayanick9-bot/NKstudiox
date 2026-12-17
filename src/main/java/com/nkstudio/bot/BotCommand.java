package com.nkstudio.bot;

import com.nkstudio.NKstudio;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class BotCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS =
            List.of("spawn", "remove", "removeall", "list", "task", "sell", "tp", "reload");
    private static final List<String> TASKS = List.of("idle", "mine", "grind", "pvp");

    private final NKstudio plugin;

    public BotCommand(NKstudio plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) { help(s, label); return true; }
        BotManager m = plugin.bots();

        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "spawn" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Player lang ang pwede mag-spawn."); return true; }
                if (a.length < 2) { s.sendMessage("§eUsage: /" + label + " spawn <name> [mine|grind|pvp|idle]"); return true; }
                NkBot.Task t = a.length >= 3 ? parseTask(a[2]) : NkBot.Task.IDLE;
                if (t == null) { s.sendMessage("§cTask: idle, mine, grind, pvp"); return true; }
                String err = m.spawn(a[1], p.getLocation(), t);
                s.sendMessage(err == null ? "§aNag-spawn ang bot §f" + a[1] + " §7(" + t + ")" : "§c" + err);
            }
            case "remove" -> {
                if (a.length < 2) { s.sendMessage("§eUsage: /" + label + " remove <name>"); return true; }
                s.sendMessage(m.remove(a[1]) ? "§aTinanggal ang bot." : "§cWalang bot na ganun.");
            }
            case "removeall" -> { m.removeAll(); s.sendMessage("§aTinanggal lahat ng bots."); }
            case "list" -> {
                s.sendMessage("§6Bots (" + m.size() + "):");
                for (NkBot b : m.all()) s.sendMessage(" §f" + b.player().getName() + " §7- " + b.task());
            }
            case "task" -> {
                if (a.length < 3) { s.sendMessage("§eUsage: /" + label + " task <name> <idle|mine|grind|pvp> [player]"); return true; }
                NkBot b = m.get(a[1]);
                NkBot.Task t = parseTask(a[2]);
                if (b == null) { s.sendMessage("§cWalang bot na ganun."); return true; }
                if (t == null) { s.sendMessage("§cTask: idle, mine, grind, pvp"); return true; }
                b.setTask(t, a.length >= 4 ? a[3] : null);
                m.save();
                s.sendMessage("§a" + a[1] + " ngayon ay: §f" + t);
            }
            case "sell" -> {
                if (a.length < 2) { s.sendMessage("§eUsage: /" + label + " sell <name>"); return true; }
                NkBot b = m.get(a[1]);
                if (b == null) { s.sendMessage("§cWalang bot na ganun."); return true; }
                plugin.sell().sell(b.player());
                s.sendMessage("§aNag-sell ang bot.");
            }
            case "tp" -> {
                if (!(s instanceof Player p)) return true;
                if (a.length < 2) { s.sendMessage("§eUsage: /" + label + " tp <name>"); return true; }
                NkBot b = m.get(a[1]);
                if (b == null) { s.sendMessage("§cWalang bot na ganun."); return true; }
                b.player().teleport(p.getLocation());
                s.sendMessage("§aNa-teleport ang bot sa iyo.");
            }
            case "reload" -> { plugin.reload(); s.sendMessage("§aNag-reload ang config."); }
            default -> help(s, label);
        }
        return true;
    }

    private NkBot.Task parseTask(String s) {
        try { return NkBot.Task.valueOf(s.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { return null; }
    }

    private void help(CommandSender s, String l) {
        s.sendMessage("§6NKstudio §7- bot commands:");
        for (String line : Arrays.asList(
                "/" + l + " spawn <name> [task]", "/" + l + " remove <name>", "/" + l + " removeall",
                "/" + l + " list", "/" + l + " task <name> <idle|mine|grind|pvp> [player]",
                "/" + l + " sell <name>", "/" + l + " tp <name>", "/" + l + " reload")) {
            s.sendMessage(" §e" + line);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(SUBS);
        else if (a.length == 2 && List.of("remove", "task", "sell", "tp").contains(a[0].toLowerCase()))
            out.addAll(plugin.bots().names());
        else if (a.length == 3 && a[0].equalsIgnoreCase("spawn")) out.addAll(TASKS);
        else if (a.length == 3 && a[0].equalsIgnoreCase("task")) out.addAll(TASKS);
        else if (a.length == 4 && a[0].equalsIgnoreCase("task"))
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        String last = a[a.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
                                                                            }
