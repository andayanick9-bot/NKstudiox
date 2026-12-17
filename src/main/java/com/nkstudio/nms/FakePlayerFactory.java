package com.nkstudio.nms;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.kyori.adventure.text.Component;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class FakePlayerFactory {

    private static Field latencyField;

    private FakePlayerFactory() {}

    public static Player spawn(String name, Location loc) {
        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        ServerLevel level = ((CraftWorld) loc.getWorld()).getHandle();

        UUID uuid = UUID.nameUUIDFromBytes(("NKBot:" + name).getBytes(StandardCharsets.UTF_8));
        GameProfile profile = new GameProfile(uuid, name);

        ServerPlayer sp = new ServerPlayer(server, level, profile, ClientInformation.createDefault());

        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);

        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        server.getPlayerList().placeNewPlayer(connection, sp, cookie);

        Player bukkit = sp.getBukkitEntity();
        bukkit.teleport(loc);
        return bukkit;
    }

    public static void remove(Player bot) {
        if (bot == null) return;
        try {
            MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
            ServerPlayer sp = ((CraftPlayer) bot).getHandle();
            server.getPlayerList().remove(sp);
        } catch (Throwable t) {
            if (bot.isOnline()) bot.kick(Component.text("NKstudio bot removed"));
        }
    }

    /** Pinapatakbo ang totoong physics ng player: lakad, talon, gravity. */
    public static void drive(Player bot, float forward, boolean jump, long tick) {
        try {
            ServerPlayer sp = ((CraftPlayer) bot).getHandle();
            sp.zza = forward;
            sp.xxa = 0f;
            sp.setJumping(jump);
            sp.setSpeed(0.1f);
            if (tick % 10 == 0) {
                sp.connection.resetPosition();
                ((ServerLevel) sp.level()).getChunkSource().move(sp);
            }
            sp.doTick();
        } catch (Throwable ignored) {
        }
    }

    public static void setPing(Player bot, int ms) {
        try {
            ServerPlayer sp = ((CraftPlayer) bot).getHandle();
            Object listener = sp.connection;
            if (latencyField == null) {
                Class<?> c = listener.getClass();
                while (c != null && latencyField == null) {
                    try {
                        Field f = c.getDeclaredField("latency");
                        f.setAccessible(true);
                        latencyField = f;
                    } catch (NoSuchFieldException e) {
                        c = c.getSuperclass();
                    }
                }
            }
            if (latencyField != null) latencyField.setInt(listener, ms);
        } catch (Throwable ignored) {
        }
    }
}
