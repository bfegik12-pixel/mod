package com.elemental.magic;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public final class Abilities {
    public static final int[] COOLDOWN = {30, 70, 140, 180, 60}; // в тиках
    private static final Map<UUID, long[]> CD = new HashMap<>();

    private static final ParticleEffect FIRE_G = Fx.grad(1f, 0.65f, 0.1f, 1f, 0.1f, 0f, 1.4f);
    private static final ParticleEffect ICE_G = Fx.grad(0.6f, 0.95f, 1f, 1f, 1f, 1f, 1.4f);
    private static final ParticleEffect BOLT_G = Fx.grad(1f, 1f, 0.4f, 0.6f, 0.3f, 1f, 1.6f);
    private static final ParticleEffect ICE_BLOCK = new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.BLUE_ICE.getDefaultState());

    private Abilities() {}

    static void msg(ServerPlayerEntity p, String s) { p.sendMessage(Text.literal(s), true); }

    // ------------------------------------------------------------ вход
    public static void handle(ServerPlayerEntity p, int slot) {
        if (slot < 0 || slot > 4 || !p.isAlive()) return;
        MagicState st = MagicState.get(p.getServer());
        int[] d = st.of(p.getUuid());
        if (d[0] < 0) { msg(p, "§cУ вас нет стихии. Найдите святилище и прочтите Книгу Стихии!"); return; }
        Element el = Element.values()[d[0]];
        ServerWorld w = p.getServerWorld();

        if (slot >= d[1]) { // способность закрыта
            if (slot > d[1]) { msg(p, "§eСначала откройте способность [" + Element.KEYS[d[1]] + "]"); return; }
            int cost = Element.COSTS[slot];
            if (!p.isCreative() && p.experienceLevel < cost) {
                msg(p, "§cНужно " + cost + " уровней опыта для «" + el.names[slot] + "» (у вас " + p.experienceLevel + ")");
                return;
            }
            if (!p.isCreative()) p.addExperienceLevels(-cost);
            d[1]++;
            st.markDirty();
            MagicState.sync(p);
            Fx.sound(w, p.getPos(), SoundEvents.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            Fx.sound(w, p.getPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.0f);
            Fx.p(w, ParticleTypes.ENCHANT, p.getPos().add(0, 1, 0), 100, 0.6, 1.0);
            for (int i = 0; i < 12; i++) { int k = i; Scheduler.later(i, () ->
                    Fx.ring(w, ParticleTypes.END_ROD, p.getPos().add(0, k * 0.2, 0), 1.2 - k * 0.05, 20)); }
            msg(p, el.code + "✦ Открыта способность [" + Element.KEYS[slot] + "] «" + el.names[slot] + "»");
            return;
        }

        long now = w.getTime();
        long[] cd = CD.computeIfAbsent(p.getUuid(), k -> new long[5]);
        if (now < cd[slot]) { msg(p, "§7Перезарядка: " + String.format("%.1f", (cd[slot] - now) / 20.0) + " c"); return; }
        cd[slot] = now + COOLDOWN[slot];

        switch (el) {
            case FIRE -> fire(p, w, slot);
            case ICE -> ice(p, w, slot);
            case LIGHTNING -> lightning(p, w, slot);
        }
    }

    // ------------------------------------------------------------ утилиты
    static void hurt(ServerPlayerEntity p, LivingEntity e, float a) { e.damage(p.getDamageSources().playerAttack(p), a); }

    static void chill(LivingEntity e, int ticks, int amp) {
        e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, amp));
        e.setFrozenTicks(Math.max(e.getFrozenTicks(), 200));
    }

    // ============================================================ ОГОНЬ
    static void fireBlast(ServerPlayerEntity p, ServerWorld w, Vec3d c, double r, float dmg) {
        Fx.p(w, ParticleTypes.EXPLOSION_EMITTER, c, 1, 0, 0);
        Fx.p(w, ParticleTypes.FLAME, c, (int) (r * 35), r * 0.1 + 0.2, 0.3);
        Fx.p(w, ParticleTypes.LAVA, c, (int) (r * 7), r * 0.2, 0);
        Fx.p(w, ParticleTypes.LARGE_SMOKE, c, (int) (r * 6), r * 0.25, 0.05);
        for (int i = 1; i <= 4; i++) {
            int k = i;
            Scheduler.later(i, () -> {
                Fx.ring(w, FIRE_G, c.add(0, 0.3, 0), r * k / 4.0 * 1.4, 36);
                Fx.ring(w, ParticleTypes.FLAME, c.add(0, 0.3, 0), r * k / 4.0 * 1.4, 24);
            });
        }
        Fx.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0f, 1.2f);
        for (LivingEntity e : Fx.near(w, p, c, r)) {
            hurt(p, e, dmg);
            e.setOnFireFor(6);
            Fx.push(e, Fx.mid(e).subtract(c).normalize().multiply(0.7).add(0, 0.35, 0));
        }
    }

    static void fire(ServerPlayerEntity p, ServerWorld w, int slot) {
        switch (slot) {
            // Z — Комета Феникса: огненная спираль с взрывом
            case 0 -> {
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_BLAZE_SHOOT, 1.2f, 0.7f);
                Fx.projectile(p, 45, 2.2, (ww, pos, dir, i) -> {
                    Fx.p(ww, ParticleTypes.FLAME, pos, 6, 0.15, 0.02);
                    Fx.p(ww, ParticleTypes.LARGE_SMOKE, pos, 1, 0.1, 0.01);
                    Vec3d[] b = Fx.basis(dir);
                    for (int k = 0; k < 3; k++) {
                        double a = i * 0.8 + k * Math.PI * 2 / 3;
                        Vec3d o = pos.add(b[0].multiply(Math.cos(a) * 0.7)).add(b[1].multiply(Math.sin(a) * 0.7));
                        Fx.one(ww, FIRE_G, o.x, o.y, o.z);
                        Fx.p(ww, ParticleTypes.SOUL_FIRE_FLAME, o, 1, 0.02, 0.01);
                    }
                }, hit -> fireBlast(p, w, hit, 3.8, 9f));
            }
            // X — Кольцо Инферно: расходящаяся волна огня с огненными столбами
            case 1 -> {
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_DRAGON_FIREBALL_EXPLODE, 1.5f, 0.8f);
                Vec3d c = p.getPos();
                Set<LivingEntity> hit = new HashSet<>();
                for (int i = 0; i < 10; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        double r = 1 + k * 0.8;
                        Fx.ring(w, ParticleTypes.FLAME, c.add(0, 0.15, 0), r, (int) (r * 14));
                        Fx.ring(w, FIRE_G, c.add(0, 0.7, 0), r * 0.9, (int) (r * 8));
                        Fx.ring(w, ParticleTypes.SOUL_FIRE_FLAME, c.add(0, 1.4, 0), r * 0.7, (int) (r * 6));
                        for (int j = 0; j < 6; j++) {
                            double a = j * Math.PI / 3 + k * 0.35;
                            for (int h = 0; h < 8; h++)
                                w.spawnParticles(ParticleTypes.FLAME, c.x + Math.cos(a) * r, c.y + h * 0.3, c.z + Math.sin(a) * r, 1, 0.05, 0, 0.05, 0.01);
                        }
                        for (LivingEntity e : Fx.near(w, p, c, r + 1.2)) {
                            double hd = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
                            if (hd >= r - 1.2 && hit.add(e)) {
                                hurt(p, e, 7f); e.setOnFireFor(6);
                                Fx.push(e, new Vec3d(e.getX() - c.x, 0, e.getZ() - c.z).normalize().multiply(0.9).add(0, 0.4, 0));
                            }
                        }
                    });
                }
            }
            // C — Метеоритный дождь
            case 2 -> {
                Vec3d t = Fx.traceEnd(p, 32);
                Fx.sound(w, p.getPos(), SoundEvents.ITEM_FIRECHARGE_USE, 1.5f, 0.6f);
                for (int i = 0; i < 4; i++) { int k = i; Scheduler.later(i * 5, () ->
                        Fx.ring(w, FIRE_G, t.add(0, 0.3, 0), 5.5 - k * 0.5, 40)); }
                for (int m = 0; m < 12; m++) {
                    double ox = (Fx.R.nextDouble() - .5) * 10, oz = (Fx.R.nextDouble() - .5) * 10;
                    Vec3d tg = new Vec3d(t.x + ox, Fx.groundY(w, t.x + ox, t.y, t.z + oz), t.z + oz);
                    Scheduler.later(10 + m * 4, () -> {
                        Vec3d from = tg.add(6, 26, 3);
                        for (int s = 0; s <= 6; s++) {
                            int ss = s;
                            Scheduler.later(s, () -> {
                                Vec3d pos = from.lerp(tg, ss / 6.0);
                                Fx.p(w, ParticleTypes.FLAME, pos, 14, 0.3, 0.05);
                                Fx.p(w, ParticleTypes.LAVA, pos, 2, 0.2, 0);
                                Fx.p(w, ParticleTypes.LARGE_SMOKE, pos, 3, 0.3, 0.02);
                                Fx.one(w, FIRE_G, pos.x, pos.y, pos.z);
                            });
                        }
                        Scheduler.later(7, () -> fireBlast(p, w, tg, 3.0, 6f));
                    });
                }
            }
            // V — Дыхание Дракона: двойная спираль огня и душевного пламени
            case 3 -> {
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 1.5f, 0.6f);
                Vec3d s = p.getEyePos().subtract(0, 0.3, 0);
                Vec3d dir = p.getRotationVec(1f);
                double len = Math.min(24, s.distanceTo(Fx.traceEnd(p, 24)));
                Vec3d[] b = Fx.basis(dir);
                Set<LivingEntity> hit = new HashSet<>();
                int steps = (int) (len / 1.2);
                for (int i = 0; i <= steps; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        double d = k * 1.2 + 1;
                        Vec3d pos = s.add(dir.multiply(d));
                        double rad = 0.4 + d * 0.07;
                        for (int j = 0; j < 4; j++) {
                            double a = d * 0.9 + j * Math.PI / 2;
                            Vec3d o = pos.add(b[0].multiply(Math.cos(a) * rad)).add(b[1].multiply(Math.sin(a) * rad));
                            Fx.p(w, j % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME, o, 2, 0.05, 0.01);
                            Fx.one(w, FIRE_G, o.x, o.y, o.z);
                        }
                        Fx.p(w, ParticleTypes.FLAME, pos, 10, rad * 0.6, 0.04);
                        Fx.p(w, ParticleTypes.LAVA, pos, 1, rad, 0);
                        Fx.p(w, ParticleTypes.SMOKE, pos, 2, rad * 0.5, 0.02);
                        for (LivingEntity e : Fx.near(w, p, pos, rad + 1.2)) {
                            if (hit.add(e)) { hurt(p, e, 8f); e.setOnFireFor(8); Fx.push(e, dir.multiply(0.8).add(0, 0.25, 0)); }
                        }
                    });
                }
                Scheduler.later(steps + 1, () -> {
                    Vec3d e = s.add(dir.multiply(len));
                    Fx.p(w, ParticleTypes.EXPLOSION, e, 6, 1, 0);
                    Fx.p(w, ParticleTypes.FLAME, e, 80, 1, 0.25);
                });
            }
            // F — Огненный рывок
            case 4 -> {
                Vec3d dir = p.getRotationVec(1f);
                Fx.push(p, new Vec3d(dir.x * 1.9, Math.max(dir.y * 1.5, 0.25), dir.z * 1.9));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 80, 0, false, false));
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_BLAZE_SHOOT, 1.2f, 1.4f);
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 0.8f);
                Vec3d[] b = Fx.basis(dir);
                Set<LivingEntity> hit = new HashSet<>();
                for (int i = 0; i < 10; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        if (p.isRemoved()) return;
                        Vec3d c = p.getPos().add(0, 1, 0);
                        Fx.plane(w, ParticleTypes.FLAME, c, b[0], b[1], 1.1, 16);
                        Fx.plane(w, FIRE_G, c, b[0], b[1], 0.6, 10);
                        Fx.p(w, ParticleTypes.FLAME, c, 15, 0.3, 0.05);
                        Fx.p(w, ParticleTypes.SOUL_FIRE_FLAME, c, 6, 0.3, 0.03);
                        Fx.p(w, ParticleTypes.LAVA, c, 1, 0.4, 0);
                        for (LivingEntity e : Fx.near(w, p, c, 2.2))
                            if (hit.add(e)) { hurt(p, e, 5f); e.setOnFireFor(5); Fx.push(e, dir.multiply(0.6).add(0, 0.3, 0)); }
                    });
                }
                Scheduler.later(11, () -> { p.fallDistance = 0; });
            }
        }
    }

    // ============================================================ ЛЁД
    static void iceBurst(ServerPlayerEntity p, ServerWorld w, Vec3d c, double r, float dmg, int slowAmp) {
        Fx.p(w, ICE_BLOCK, c, (int) (r * 25), r * 0.2, 0.2);
        Fx.p(w, ParticleTypes.SNOWFLAKE, c, (int) (r * 20), r * 0.3, 0.15);
        Fx.p(w, ParticleTypes.END_ROD, c, (int) (r * 8), r * 0.2, 0.2);
        for (int i = 1; i <= 4; i++) {
            int k = i;
            Scheduler.later(i, () -> {
                Fx.ring(w, ICE_G, c.add(0, 0.3, 0), r * k / 4.0 * 1.3, 32);
                Fx.ring(w, ParticleTypes.SNOWFLAKE, c.add(0, 0.5, 0), r * k / 4.0 * 1.3, 24);
            });
        }
        Fx.sound(w, c, SoundEvents.BLOCK_GLASS_BREAK, 1.5f, 0.7f);
        Fx.sound(w, c, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.5f, 1.2f);
        for (LivingEntity e : Fx.near(w, p, c, r)) {
            hurt(p, e, dmg); chill(e, 80, slowAmp);
            Fx.push(e, Fx.mid(e).subtract(c).normalize().multiply(0.4).add(0, 0.2, 0));
        }
    }

    static void ice(ServerPlayerEntity p, ServerWorld w, int slot) {
        switch (slot) {
            // Z — Ледяной осколок
            case 0 -> {
                Fx.sound(w, p.getPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.8f);
                Fx.projectile(p, 45, 3.0, (ww, pos, dir, i) -> {
                    Fx.p(ww, ParticleTypes.SNOWFLAKE, pos, 4, 0.12, 0.01);
                    for (double t = 0; t < 1.3; t += 0.3) { Vec3d q = pos.subtract(dir.multiply(t)); Fx.one(ww, ParticleTypes.END_ROD, q.x, q.y, q.z); }
                    Vec3d[] b = Fx.basis(dir);
                    for (int k = 0; k < 2; k++) {
                        double a = i * 0.9 + k * Math.PI;
                        Vec3d o = pos.add(b[0].multiply(Math.cos(a) * 0.55)).add(b[1].multiply(Math.sin(a) * 0.55));
                        Fx.one(ww, ICE_G, o.x, o.y, o.z);
                    }
                }, hit -> iceBurst(p, w, hit, 3.0, 8f, 2));
            }
            // X — Ледяная нова: расширяющийся купол
            case 1 -> {
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.6f);
                Fx.sound(w, p.getPos(), SoundEvents.BLOCK_GLASS_BREAK, 1.0f, 0.5f);
                Vec3d c = p.getPos();
                Set<LivingEntity> hit = new HashSet<>();
                double[] phis = {0, 25, 50, 70};
                for (int i = 0; i < 10; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        double r = 1 + k * 0.75;
                        for (double phi : phis) {
                            double rad = Math.toRadians(phi);
                            Vec3d cc = c.add(0, 0.2 + Math.sin(rad) * r * 0.6, 0);
                            Fx.ring(w, k % 2 == 0 ? ParticleTypes.SNOWFLAKE : ICE_G, cc, r * Math.cos(rad), (int) (r * 8));
                        }
                        for (int j = 0; j < 8; j++) {
                            double a = j * Math.PI / 4 + k * 0.2;
                            for (int h = 0; h < 5; h++)
                                w.spawnParticles(ParticleTypes.END_ROD, c.x + Math.cos(a) * r, c.y + h * 0.35, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
                        }
                        for (LivingEntity e : Fx.near(w, p, c, r + 1.2)) {
                            double hd = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
                            if (hd >= r - 1.2 && hit.add(e)) {
                                hurt(p, e, 6f); chill(e, 100, 3);
                                Fx.push(e, new Vec3d(e.getX() - c.x, 0, e.getZ() - c.z).normalize().multiply(0.5).add(0, 0.25, 0));
                            }
                        }
                    });
                }
                Scheduler.later(10, () -> Fx.p(w, ICE_BLOCK, c.add(0, 1, 0), 120, 3, 0.3));
            }
            // C — Метель
            case 2 -> {
                Vec3d t = Fx.traceEnd(p, 22);
                for (int i = 0; i < 50; i++) {
                    int k = i;
                    Scheduler.later(i * 2, () -> {
                        w.spawnParticles(ParticleTypes.SNOWFLAKE, t.x, t.y + 3, t.z, 45, 4.5, 3, 4.5, 0.08);
                        for (int j = 0; j < 3; j++) {
                            double a = k * 0.5 + j * 2.094, r = 4.5 - (k % 10) * 0.12;
                            Vec3d o = t.add(Math.cos(a) * r, 0.4 + (k % 10) * 0.45, Math.sin(a) * r);
                            Fx.one(w, ICE_G, o.x, o.y, o.z);
                            Fx.p(w, ParticleTypes.CLOUD, o, 1, 0.2, 0.01);
                        }
                        if (k % 10 == 0) Fx.sound(w, t, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1f, 0.7f);
                        if (k % 5 == 0)
                            for (LivingEntity e : Fx.near(w, p, t.add(0, 1, 0), 5.5)) { hurt(p, e, 2.5f); chill(e, 50, 1); }
                    });
                }
            }
            // V — Шипы Ледника
            case 3 -> {
                Vec3d look = p.getRotationVec(1f);
                Vec3d dir = new Vec3d(look.x, 0, look.z).normalize();
                Vec3d side = new Vec3d(-dir.z, 0, dir.x);
                Vec3d s = p.getPos();
                Set<LivingEntity> hit = new HashSet<>();
                for (int i = 0; i < 14; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        double d = 2 + k * 1.4;
                        for (double off : new double[]{-1.3, 0, 1.3}) {
                            double scale = off == 0 ? 1.0 : 0.6;
                            double x = s.x + dir.x * d + side.x * off, z = s.z + dir.z * d + side.z * off;
                            Vec3d base = new Vec3d(x, Fx.groundY(w, x, s.y, z), z);
                            for (int h = 0; h < 10; h++) {
                                double rad = (1 - h / 10.0) * 0.8 * scale, y = base.y + h * 0.35 * scale;
                                for (int q = 0; q < 4; q++) {
                                    double a = q * Math.PI / 2 + h * 0.3;
                                    w.spawnParticles(ICE_BLOCK, x + Math.cos(a) * rad, y, z + Math.sin(a) * rad, 1, 0, 0, 0, 0);
                                }
                                Fx.one(w, ParticleTypes.END_ROD, x, y, z);
                            }
                            Fx.p(w, ParticleTypes.SNOWFLAKE, base.add(0, 1, 0), 10, 0.6, 0.05);
                            for (LivingEntity e : Fx.near(w, p, base.add(0, 1, 0), 1.8))
                                if (hit.add(e)) { hurt(p, e, 8f); chill(e, 80, 2); Fx.push(e, new Vec3d(0, 0.9, 0)); }
                        }
                        Fx.sound(w, s.add(dir.multiply(d)), SoundEvents.BLOCK_GLASS_BREAK, 0.7f, 1.5f);
                    });
                }
            }
            // F — Ледяное скольжение
            case 4 -> {
                Vec3d look = p.getRotationVec(1f);
                Vec3d dir = new Vec3d(look.x, 0, look.z).normalize();
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.2f, 1.5f);
                Set<LivingEntity> hit = new HashSet<>();
                for (int i = 0; i < 16; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        if (p.isRemoved()) return;
                        Fx.push(p, new Vec3d(dir.x * 1.0, p.isOnGround() ? 0 : -0.1, dir.z * 1.0));
                        Vec3d f = p.getPos();
                        Fx.p(w, ParticleTypes.SNOWFLAKE, f.add(0, 0.2, 0), 8, 0.35, 0.02);
                        Fx.p(w, ICE_BLOCK, f.add(0, 0.1, 0), 4, 0.3, 0.1);
                        Fx.p(w, ParticleTypes.CLOUD, f.add(0, 0.1, 0), 2, 0.25, 0.01);
                        for (int j = 0; j < 3; j++) {
                            double a = k * 0.7 + j * 2.094;
                            Fx.one(w, ICE_G, f.x + Math.cos(a) * 0.9, f.y + 0.2 + (k % 8) * 0.2, f.z + Math.sin(a) * 0.9);
                        }
                        for (LivingEntity e : Fx.near(w, p, f.add(0, 1, 0), 1.8))
                            if (hit.add(e)) { hurt(p, e, 4f); chill(e, 60, 2); Fx.push(e, new Vec3d(-dir.z, 0.3, dir.x).multiply(0.6)); }
                    });
                }
                Scheduler.later(17, () -> { p.fallDistance = 0; });
            }
        }
    }

    // ============================================================ МОЛНИЯ
    static void lightning(ServerPlayerEntity p, ServerWorld w, int slot) {
        switch (slot) {
            // Z — Цепная молния
            case 0 -> {
                Vec3d s = p.getEyePos().subtract(0, 0.3, 0);
                Vec3d end = Fx.traceEnd(p, 28);
                LivingEntity first = Fx.firstEntity(p, s, end);
                if (first == null) { // ближайшая цель в конусе
                    Vec3d look = p.getRotationVec(1f); double bestDot = 0.93;
                    for (LivingEntity e : Fx.near(w, p, s, 20)) {
                        double dot = Fx.mid(e).subtract(s).normalize().dotProduct(look);
                        if (dot > bestDot) { bestDot = dot; first = e; }
                    }
                }
                Fx.sound(w, p.getPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 2.0f);
                if (first == null) { Fx.bolt(w, s, end, 0.5); Fx.p(w, ParticleTypes.ELECTRIC_SPARK, end, 30, 0.4, 0.3); return; }
                List<LivingEntity> chain = new ArrayList<>();
                chain.add(first);
                for (int n = 0; n < 4; n++) {
                    LivingEntity last = chain.get(chain.size() - 1), best = null; double bd = 64;
                    for (LivingEntity e : Fx.near(w, p, Fx.mid(last), 8)) {
                        if (chain.contains(e)) continue;
                        double d = Fx.mid(e).squaredDistanceTo(Fx.mid(last));
                        if (d < bd) { bd = d; best = e; }
                    }
                    if (best == null) break;
                    chain.add(best);
                }
                List<Vec3d> pts = new ArrayList<>();
                pts.add(s);
                for (LivingEntity e : chain) pts.add(Fx.mid(e));
                for (int i = 0; i < chain.size(); i++) {
                    int k = i;
                    Scheduler.later(i * 3, () -> {
                        LivingEntity e = chain.get(k);
                        Fx.bolt(w, pts.get(k), pts.get(k + 1), 0.45);
                        Fx.p(w, ParticleTypes.ELECTRIC_SPARK, pts.get(k + 1), 30, 0.5, 0.3);
                        Fx.one(w, ParticleTypes.FLASH, pts.get(k + 1).x, pts.get(k + 1).y, pts.get(k + 1).z);
                        hurt(p, e, 7f);
                        Fx.sound(w, pts.get(k + 1), SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 2.0f);
                    });
                }
            }
            // X — Удар грома
            case 1 -> {
                Vec3d t = Fx.traceEnd(p, 40);
                Fx.sound(w, p.getPos(), SoundEvents.ITEM_TRIDENT_THUNDER, 1.2f, 1.2f);
                for (int i = 0; i < 16; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        double r = 4.0 * (1 - k / 16.0) + 0.3;
                        Fx.ring(w, ParticleTypes.ELECTRIC_SPARK, t.add(0, 0.2, 0), r, 30);
                        Fx.ring(w, BOLT_G, t.add(0, 0.2, 0), r * 0.8, 18);
                        if (k > 8) for (double y = 0; y < 30; y += 2) Fx.one(w, ParticleTypes.END_ROD, t.x, t.y + y, t.z);
                    });
                }
                Scheduler.later(16, () -> {
                    LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(w);
                    if (bolt != null) { bolt.refreshPositionAfterTeleport(t); bolt.setCosmetic(true); w.spawnEntity(bolt); }
                    Vec3d sky = t.add(0, 35, 0);
                    Fx.bolt(w, sky, t, 1.2); Fx.bolt(w, sky, t, 1.6);
                    for (int i = 0; i < 3; i++) Fx.bolt(w, t.add(0, 6 + i * 3, 0), t.add((Fx.R.nextDouble() - .5) * 8, 0.3, (Fx.R.nextDouble() - .5) * 8), 0.5);
                    Fx.p(w, ParticleTypes.ELECTRIC_SPARK, t, 120, 1.5, 0.5);
                    Fx.one(w, ParticleTypes.FLASH, t.x, t.y + 1, t.z);
                    Fx.sound(w, t, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 3f, 1f);
                    for (LivingEntity e : Fx.near(w, p, t, 4.5)) {
                        hurt(p, e, 14f);
                        e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 2));
                        Fx.push(e, Fx.mid(e).subtract(t).normalize().multiply(0.6).add(0, 0.5, 0));
                    }
                });
            }
            // C — Грозовая аура
            case 2 -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 100, 1));
                Fx.sound(w, p.getPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, 1.2f, 1.8f);
                for (int i = 0; i < 100; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        if (p.isRemoved() || !p.isAlive()) return;
                        Vec3d c = p.getPos();
                        Vec3d orb0 = c;
                        for (int j = 0; j < 3; j++) {
                            double a = k * 0.25 + j * 2.094, yy = 1.0 + Math.sin(k * 0.15 + j * 2) * 0.7;
                            Vec3d orb = c.add(Math.cos(a) * 2.2, yy, Math.sin(a) * 2.2);
                            if (j == 0) orb0 = orb;
                            Fx.p(w, ParticleTypes.END_ROD, orb, 2, 0.05, 0);
                            Fx.p(w, ParticleTypes.ELECTRIC_SPARK, orb, 3, 0.25, 0.2);
                            Fx.one(w, BOLT_G, orb.x, orb.y, orb.z);
                        }
                        if (k % 5 == 0) Fx.ring(w, BOLT_G, c.add(0, 0.1, 0), 2.2, 24);
                        if (k % 12 == 0) {
                            int n = 0;
                            for (LivingEntity e : Fx.near(w, p, c.add(0, 1, 0), 5.5)) {
                                if (n++ >= 3) break;
                                Fx.bolt(w, orb0, Fx.mid(e), 0.35);
                                hurt(p, e, 3.5f);
                                Fx.sound(w, Fx.mid(e), SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4f, 2f);
                            }
                        }
                    });
                }
            }
            // V — Громовой луч
            case 3 -> {
                Fx.sound(w, p.getPos(), SoundEvents.ITEM_TRIDENT_THUNDER, 1.5f, 0.8f);
                for (int i = 0; i < 14; i++) {
                    int k = i;
                    Scheduler.later(i, () -> {
                        if (p.isRemoved()) return;
                        Vec3d src = p.getEyePos().add(p.getRotationVec(1f).multiply(1.2));
                        double r = 3.2 - k * 0.2;
                        for (int j = 0; j < 14; j++) {
                            double th = Fx.R.nextDouble() * Math.PI * 2, ph = Math.acos(2 * Fx.R.nextDouble() - 1);
                            Fx.one(w, ParticleTypes.ELECTRIC_SPARK, src.x + r * Math.sin(ph) * Math.cos(th), src.y + r * Math.cos(ph), src.z + r * Math.sin(ph) * Math.sin(th));
                        }
                        Fx.p(w, ParticleTypes.END_ROD, src, 2, 0.1, 0);
                    });
                }
                Scheduler.later(14, () -> {
                    if (p.isRemoved()) return;
                    Vec3d dir = p.getRotationVec(1f);
                    Vec3d s = p.getEyePos().subtract(0, 0.25, 0).add(dir.multiply(0.8));
                    Vec3d end = Fx.traceEnd(p, 40);
                    Fx.bolt(w, s, end, 0.5); Fx.bolt(w, s, end, 0.8); Fx.bolt(w, s, end, 1.2);
                    double len = s.distanceTo(end);
                    for (double d = 0; d < len; d += 0.4) { Vec3d q = s.add(dir.multiply(d)); Fx.one(w, BOLT_G, q.x, q.y, q.z); }
                    Fx.one(w, ParticleTypes.FLASH, end.x, end.y, end.z);
                    Fx.p(w, ParticleTypes.EXPLOSION, end, 4, 0.8, 0);
                    Fx.p(w, ParticleTypes.ELECTRIC_SPARK, end, 80, 1.2, 0.4);
                    Fx.sound(w, p.getPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 1.2f);
                    for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, new Box(s, end).expand(2), x -> x != p && x.isAlive() && !x.isSpectator()))
                        if (Fx.distSeg(Fx.mid(e), s, end) <= 1.8) { hurt(p, e, 14f); Fx.push(e, dir.multiply(0.9).add(0, 0.3, 0)); }
                    Fx.push(p, dir.multiply(-0.4));
                });
            }
            // F — Молниеносный рывок (мгновенный блинк)
            case 4 -> {
                Vec3d s = p.getPos(), look = p.getRotationVec(1f);
                double maxD = p.getEyePos().distanceTo(Fx.traceEnd(p, 14)) - 0.5, best = 0;
                for (double t = Math.min(14, maxD); t >= 1; t -= 0.5) {
                    Vec3d cand = s.add(look.multiply(t));
                    if (w.isSpaceEmpty(p, p.getBoundingBox().offset(cand.subtract(s)))) { best = t; break; }
                }
                if (best < 1) { msg(p, "§7Путь заблокирован"); return; }
                Vec3d dest = s.add(look.multiply(best));
                Vec3d a = s.add(0, 1, 0), b = dest.add(0, 1, 0);
                Fx.bolt(w, a, b, 0.5); Fx.bolt(w, a, b, 0.9);
                for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, new Box(a, b).expand(2), x -> x != p && x.isAlive() && !x.isSpectator()))
                    if (Fx.distSeg(Fx.mid(e), a, b) <= 1.8) hurt(p, e, 6f);
                p.networkHandler.requestTeleport(dest.x, dest.y, dest.z, p.getYaw(), p.getPitch());
                p.fallDistance = 0;
                Fx.sound(w, s, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1f, 1.8f);
                Fx.sound(w, dest, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1f, 2f);
                Fx.p(w, ParticleTypes.ELECTRIC_SPARK, a, 60, 0.5, 0.4);
                Fx.p(w, ParticleTypes.ELECTRIC_SPARK, b, 60, 0.5, 0.4);
                Fx.one(w, ParticleTypes.FLASH, b.x, b.y, b.z);
                Fx.ring(w, BOLT_G, dest.add(0, 0.2, 0), 1.6, 24);
                Scheduler.later(2, () -> {
                    for (int i = 0; i < 4; i++)
                        Fx.bolt(w, dest.add(0, 1, 0), dest.add((Fx.R.nextDouble() - .5) * 4, Fx.R.nextDouble() * 2, (Fx.R.nextDouble() - .5) * 4), 0.3);
                });
            }
        }
    }
}
