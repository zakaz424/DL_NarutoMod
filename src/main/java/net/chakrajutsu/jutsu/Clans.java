package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.chakrajutsu.network.ClanActionPayload;
import net.chakrajutsu.network.ClanPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Кланы — наработка на будущее: название и список людей, хранится в мире. Пока даёт одно: чакра своих не пугает и не давит,
 * её видно белыми штрихами вместо чёрных (Mobility.sense). Зовёт любой из клана, приглашение живёт до перезапуска сервера.
 */
public final class Clans extends SavedData {
    public static final int NAME_MAX = 24;
    private static final String FILE = "chakrajutsu_clans";
    private static final SavedData.Factory<Clans> FACTORY = new SavedData.Factory<>(Clans::new, Clans::load);

    /** Люди — по порядку вступления: первый старший. */
    private static final class Clan {
        final String name;
        final Map<UUID, String> members = new LinkedHashMap<>();

        Clan(String name) {
            this.name = name;
        }
    }

    private final List<Clan> clans = new ArrayList<>();
    private final Map<UUID, Clan> invites = new HashMap<>();

    private static Clans of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    private static Clans load(CompoundTag tag, HolderLookup.Provider lookup) {
        Clans out = new Clans();
        for (Tag t : tag.getList("clans", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Clan clan = new Clan(c.getString("name"));
            for (Tag m : c.getList("members", Tag.TAG_COMPOUND)) {
                CompoundTag member = (CompoundTag) m;
                if (member.hasUUID("id")) clan.members.put(member.getUUID("id"), member.getString("name"));
            }
            if (!clan.members.isEmpty()) out.clans.add(clan);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Clan clan : clans) {
            CompoundTag c = new CompoundTag();
            c.putString("name", clan.name);
            ListTag members = new ListTag();
            clan.members.forEach((id, name) -> {
                CompoundTag m = new CompoundTag();
                m.putUUID("id", id);
                m.putString("name", name);
                members.add(m);
            });
            c.put("members", members);
            list.add(c);
        }
        tag.put("clans", list);
        return tag;
    }

    private Clan clan(UUID player) {
        for (Clan c : clans) if (c.members.containsKey(player)) return c;
        return null;
    }

    /** Из одного ли они клана. */
    public static boolean same(ServerPlayer a, ServerPlayer b) {
        Clan c = of(a.getServer()).clan(a.getUUID());
        return c != null && c.members.containsKey(b.getUUID());
    }

    public static void onAction(ServerPlayer p, int kind, String text) {
        Clans all = of(p.getServer());
        Clan own = all.clan(p.getUUID());
        switch (kind) {
            case ClanActionPayload.CREATE -> {
                String name = text.strip();
                if (own != null || name.isEmpty() || name.length() > NAME_MAX) return;
                if (all.clans.stream().anyMatch(c -> c.name.equalsIgnoreCase(name))) {
                    p.displayClientMessage(Component.translatable("msg.chakrajutsu.clan_taken"), true);
                    return;
                }
                Clan c = new Clan(name);
                c.members.put(p.getUUID(), p.getGameProfile().getName());
                all.clans.add(c);
                all.invites.remove(p.getUUID());
                all.setDirty();
            }
            case ClanActionPayload.INVITE -> {
                ServerPlayer other = p.getServer().getPlayerList().getPlayerByName(text);
                if (own == null || other == null || all.clan(other.getUUID()) != null || all.invites.get(other.getUUID()) == own) return;
                all.invites.put(other.getUUID(), own);
                other.sendSystemMessage(Component.translatable("msg.chakrajutsu.clan_invite", p.getDisplayName(), own.name, Component.keybind("key.chakrajutsu.clan")));
            }
            case ClanActionPayload.ACCEPT -> {
                Clan to = all.invites.remove(p.getUUID());
                if (own != null || to == null || !all.clans.contains(to)) return;
                to.members.put(p.getUUID(), p.getGameProfile().getName());
                all.setDirty();
            }
            case ClanActionPayload.DECLINE -> all.invites.remove(p.getUUID());
            case ClanActionPayload.LEAVE -> {
                if (own == null) return;
                own.members.remove(p.getUUID());
                if (own.members.isEmpty()) all.clans.remove(own);
                all.setDirty();
            }
            default -> {
                all.send(p);
                return;
            }
        }
        // Список у всех, у кого открыто меню, меняется сразу.
        for (ServerPlayer other : p.getServer().getPlayerList().getPlayers()) all.send(other);
    }

    private void send(ServerPlayer p) {
        Clan own = clan(p.getUUID()), invite = invites.get(p.getUUID());
        var online = p.getServer().getPlayerList();
        List<ClanPayload.Member> members = new ArrayList<>();
        List<String> free = new ArrayList<>();
        if (own != null) {
            own.members.forEach((id, name) -> members.add(new ClanPayload.Member(name, online.getPlayer(id) != null)));
            for (ServerPlayer other : online.getPlayers()) {
                if (clan(other.getUUID()) == null && invites.get(other.getUUID()) != own) free.add(other.getGameProfile().getName());
            }
        }
        PacketDistributor.sendToPlayer(p, new ClanPayload(own == null ? "" : own.name, members,
                invite == null || !clans.contains(invite) ? "" : invite.name, free));
    }
}