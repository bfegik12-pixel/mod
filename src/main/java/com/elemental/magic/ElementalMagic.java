package com.elemental.magic;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.world.gen.GenerationStep;

public class ElementalMagic implements ModInitializer {
    public static final String MOD_ID = "elemental_magic";
    public static final Identifier SYNC = id("sync");
    public static final Identifier CAST = id("cast");
    public static final Item[] TOMES = new Item[3];

    public static Identifier id(String path) { return new Identifier(MOD_ID, path); }

    @Override
    public void onInitialize() {
        for (Element e : Element.values()) {
            TOMES[e.ordinal()] = Registry.register(Registries.ITEM, id(e.id + "_tome"),
                    new TomeItem(new FabricItemSettings().maxCount(1).rarity(Rarity.EPIC), e));
        }
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            for (Item t : TOMES) entries.add(t);
        });

        Scheduler.init();

        Registry.register(Registries.FEATURE, id("shrine"), new ShrineFeature());
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
                GenerationStep.Feature.SURFACE_STRUCTURES,
                RegistryKey.of(RegistryKeys.PLACED_FEATURE, id("shrine")));

        ServerPlayNetworking.registerGlobalReceiver(CAST, (server, player, handler, buf, sender) -> {
            int slot = buf.readInt();
            server.execute(() -> Abilities.handle(player, slot));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> MagicState.sync(handler.player));
    }
}
