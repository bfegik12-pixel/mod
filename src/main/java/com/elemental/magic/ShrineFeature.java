package com.elemental.magic;

import net.minecraft.block.*;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/** Святилище стихии: площадка 9x9, 4 колонны и сундук с Книгой Стихии на постаменте. */
public class ShrineFeature extends Feature<DefaultFeatureConfig> {
    public ShrineFeature() { super(DefaultFeatureConfig.CODEC); }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        StructureWorldAccess w = ctx.getWorld();
        BlockPos o = ctx.getOrigin();
        Random r = ctx.getRandom();

        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int dx = -4; dx <= 4; dx += 4) {
            for (int dz = -4; dz <= 4; dz += 4) {
                int h = w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, o.getX() + dx, o.getZ() + dz);
                if (!w.getBlockState(new BlockPos(o.getX() + dx, h - 1, o.getZ() + dz)).getFluidState().isEmpty()) return false;
                minY = Math.min(minY, h); maxY = Math.max(maxY, h);
            }
        }
        if (maxY - minY > 4) return false;

        Element el = Element.values()[r.nextInt(3)];
        BlockState floor, accent, pillar, cap, top;
        switch (el) {
            case FIRE -> { floor = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(); accent = Blocks.RED_NETHER_BRICKS.getDefaultState();
                pillar = Blocks.NETHER_BRICKS.getDefaultState(); cap = Blocks.CHISELED_NETHER_BRICKS.getDefaultState(); top = Blocks.SHROOMLIGHT.getDefaultState(); }
            case ICE -> { floor = Blocks.SMOOTH_QUARTZ.getDefaultState(); accent = Blocks.BLUE_ICE.getDefaultState();
                pillar = Blocks.PACKED_ICE.getDefaultState(); cap = Blocks.QUARTZ_PILLAR.getDefaultState(); top = Blocks.SEA_LANTERN.getDefaultState(); }
            default -> { floor = Blocks.DEEPSLATE_TILES.getDefaultState(); accent = Blocks.CUT_COPPER.getDefaultState();
                pillar = Blocks.WAXED_CUT_COPPER.getDefaultState(); cap = Blocks.COPPER_BLOCK.getDefaultState(); top = Blocks.LIGHTNING_ROD.getDefaultState(); }
        }

        int fy = maxY - 1; // уровень пола
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int x = o.getX() + dx, z = o.getZ() + dz;
                // очистка
                for (int y = fy + 1; y <= fy + 8; y++) w.setBlockState(m.set(x, y, z), Blocks.AIR.getDefaultState(), 2);
                // фундамент
                for (int y = fy - 1; y > fy - 8; y--) {
                    m.set(x, y, z);
                    if (w.getBlockState(m).isOpaque()) break;
                    w.setBlockState(m, floor, 2);
                }
                // пол
                int cheb = Math.max(Math.abs(dx), Math.abs(dz));
                w.setBlockState(m.set(x, fy, z), (cheb == 2 || cheb == 4) ? accent : floor, 2);
            }
        }
        // постамент 3x3
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                w.setBlockState(m.set(o.getX() + dx, fy + 1, o.getZ() + dz), accent, 2);
        // сундук
        BlockPos chest = new BlockPos(o.getX(), fy + 2, o.getZ());
        w.setBlockState(chest, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.SOUTH), 2);
        LootableContainerBlockEntity.setLootTable(w, r, chest, ElementalMagic.id("chests/shrine_" + el.id));
        // колонны
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int x = o.getX() + sx * 3, z = o.getZ() + sz * 3;
                for (int h = 1; h <= 4; h++) w.setBlockState(m.set(x, fy + h, z), pillar, 2);
                w.setBlockState(m.set(x, fy + 5, z), cap, 2);
                w.setBlockState(m.set(x, fy + 6, z), top, 2);
            }
        }
        return true;
    }
}
