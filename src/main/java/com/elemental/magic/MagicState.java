package com.elemental.magic;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Хранит стихию (-1 = нет) и число открытых способностей для каждого игрока. */
public class MagicState extends PersistentState {
    private final Map<UUID, int[]> data = new HashMap<>();

    public int[] of(UUID id) {
        return data.computeIfAbsent(id, k -> new int[]{-1, 0});
    }

    public static MagicState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
                .getOrCreate(MagicState::fromNbt, MagicState::new, "elemental_magic");
    }

    public static MagicState fromNbt(NbtCompound nbt) {
        MagicState s = new MagicState();
        NbtList list = nbt.getList("players", 10);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound c = list.getCompound(i);
            s.data.put(c.getUuid("id"), new int[]{c.getInt("e"), c.getInt("u")});
        }
        return s;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtList list = new NbtList();
        data.forEach((id, d) -> {
            NbtCompound c = new NbtCompound();
            c.putUuid("id", id);
            c.putInt("e", d[0]);
            c.putInt("u", d[1]);
            list.add(c);
        });
        nbt.put("players", list);
        return nbt;
    }

    public static void sync(ServerPlayerEntity p) {
        int[] d = get(p.getServer()).of(p.getUuid());
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeInt(d[0]);
        buf.writeInt(d[1]);
        ServerPlayNetworking.send(p, ElementalMagic.SYNC, buf);
    }
}
