package com.elemental.magic;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

public class TomeItem extends Item {
    private final Element element;

    public TomeItem(Settings settings, Element element) {
        super(settings);
        this.element = element;
    }

    @Override
    public boolean hasGlint(ItemStack stack) { return true; }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext ctx) {
        tooltip.add(Text.literal("ПКМ — овладеть стихией: " + element.title).formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Способности: Z X C V F").formatted(Formatting.DARK_GRAY));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            MagicState st = MagicState.get(sp.getServer());
            int[] d = st.of(sp.getUuid());
            if (d[0] >= 0) {
                sp.sendMessage(Text.literal("§cВы уже овладели стихией: " + Element.values()[d[0]].title), true);
                return TypedActionResult.fail(stack);
            }
            d[0] = element.ordinal();
            d[1] = 1;
            st.markDirty();
            MagicState.sync(sp);
            ServerWorld w = sp.getServerWorld();
            w.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BLOCK_BEACON_ACTIVATE, net.minecraft.sound.SoundCategory.PLAYERS, 1.5f, 1.3f);
            w.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.ENTITY_PLAYER_LEVELUP, net.minecraft.sound.SoundCategory.PLAYERS, 1f, 0.8f);
            w.spawnParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1, sp.getZ(), 120, 0.6, 1.0, 0.6, 1.2);
            w.spawnParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1, sp.getZ(), 40, 0.4, 0.8, 0.4, 0.15);
            sp.sendMessage(Text.literal(element.code + "✦ Вы овладели стихией: " + element.title
                    + "! §fСпособность [Z] «" + element.names[0] + "» открыта. Нажимайте следующую клавишу, чтобы открыть новую за уровни опыта."), false);
            stack.decrement(1);
        }
        return TypedActionResult.success(stack, world.isClient);
    }
}
