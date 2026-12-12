package com.elemental.magic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.DustColorTransitionParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Consumer;

/** Вспомогательные эффекты, частицы, лучи и физика. */
public final class Fx {
    public static final Random R = new Random();
    private Fx() {}

    public interface Trail { void at(ServerWorld w, Vec3d pos, Vec3d dir, int i); }

    public static DustColorTransitionParticleEffect grad(float r1, float g1, float b1, float r2, float g2, float b2, float size) {
        return new DustColorTransitionParticleEffect(new Vector3f(r1, g1, b1), new Vector3f(r2, g2, b2), size);
    }

    public static void p(ServerWorld w, ParticleEffect t, Vec3d v, int n, double spread, double speed) {
        w.spawnParticles(t, v.x, v.y, v.z, n, spread, spread, spread, speed);
    }

    public static void one(ServerWorld w, ParticleEffect t, double x, double y, double z) {
        w.spawnParticles(t, x, y, z, 1, 0, 0, 0, 0);
    }

    public static void plane(ServerWorld w, ParticleEffect t, Vec3d c, Vec3d a, Vec3d b, double r, int pts) {
        for (int i = 0; i < pts; i++) {
            double ang = i * 2 * Math.PI / pts;
            Vec3d q = c.add(a.multiply(Math.cos(ang) * r)).add(b.multiply(Math.sin(ang) * r));
            one(w, t, q.x, q.y, q.z);
        }
    }

    public static void ring(ServerWorld w, ParticleEffect t, Vec3d c, double r, int pts) {
        plane(w, t, c, new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), r, Math.max(6, pts));
    }

    /** Два вектора, перпендикулярных направлению d. */
    public static Vec3d[] basis(Vec3d d) {
        Vec3d up = Math.abs(d.y) > 0.98 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d a = d.crossProduct(up).normalize();
        Vec3d b = d.crossProduct(a).normalize();
        return new Vec3d[]{a, b};
    }

    public static void sound(ServerWorld w, Vec3d v, SoundEvent s, float vol, float pitch) {
        w.playSound(null, v.x, v.y, v.z, s, SoundCategory.PLAYERS, vol, pitch);
    }

    public static Vec3d mid(Entity e) { return e.getPos().add(0, e.getHeight() / 2, 0); }

    public static void push(Entity e, Vec3d v) {
        e.setVelocity(v);
        e.velocityModified = true;
        if (e instanceof ServerPlayerEntity sp) sp.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(sp));
    }

    public static double groundY(ServerWorld w, double x, double y, double z) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int i = 2; i > -8; i--) {
            m.set(x, y + i, z);
            if (w.getBlockState(m).isSolidBlock(w, m)) {
                BlockPos up = m.up();
                if (!w.getBlockState(up).isSolidBlock(w, up)) return m.getY() + 1;
            }
        }
        return y;
    }

    public static List<LivingEntity> near(ServerWorld w, Entity self, Vec3d c, double r) {
        return w.getEntitiesByClass(LivingEntity.class,
                new Box(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r),
                e -> e != self && e.isAlive() && !e.isSpectator()
                        && mid(e).squaredDistanceTo(c) <= (r + e.getWidth() / 2) * (r + e.getWidth() / 2));
    }

    public static Vec3d traceEnd(ServerPlayerEntity p, double range) {
        Vec3d s = p.getEyePos(), e = s.add(p.getRotationVec(1f).multiply(range));
        BlockHitResult b = p.getServerWorld().raycast(new RaycastContext(s, e,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        return b.getType() == HitResult.Type.MISS ? e : b.getPos();
    }

    public static LivingEntity firstEntity(ServerPlayerEntity p, Vec3d s, Vec3d e) {
        LivingEntity best = null; double bd = Double.MAX_VALUE;
        for (LivingEntity t : p.getServerWorld().getEntitiesByClass(LivingEntity.class, new Box(s, e).expand(1.5),
                x -> x != p && x.isAlive() && !x.isSpectator())) {
            Optional<Vec3d> hit = t.getBoundingBox().expand(0.35).raycast(s, e);
            if (hit.isPresent()) {
                double d = s.squaredDistanceTo(hit.get());
                if (d < bd) { bd = d; best = t; }
            }
        }
        return best;
    }

    public static double distSeg(Vec3d pt, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double l = ab.lengthSquared();
        double t = l == 0 ? 0 : MathHelper.clamp(pt.subtract(a).dotProduct(ab) / l, 0, 1);
        return pt.distanceTo(a.add(ab.multiply(t)));
    }

    /** Летящий снаряд: рассчитывается заранее, анимируется по тикам. */
    public static void projectile(ServerPlayerEntity p, double range, double speed, Trail trail, Consumer<Vec3d> onHit) {
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVec(1f);
        Vec3d s = p.getEyePos().add(look.multiply(0.8)).subtract(0, 0.3, 0);
        Vec3d end = traceEnd(p, range);
        LivingEntity t = firstEntity(p, s, end);
        Vec3d hit = t != null ? mid(t) : end;
        double dist = s.distanceTo(hit);
        Vec3d dir = dist < 0.5 ? look : hit.subtract(s).normalize();
        int steps = (int) Math.ceil(dist / speed);
        for (int i = 0; i <= steps; i++) {
            int k = i;
            Scheduler.later(i, () -> trail.at(w, s.add(dir.multiply(Math.min(k * speed, dist))), dir, k));
        }
        Scheduler.later(steps + 1, () -> onHit.accept(hit));
    }

    /** Зигзагообразная электрическая дуга. */
    public static void bolt(ServerWorld w, Vec3d a, Vec3d b, double jitter) {
        double len = a.distanceTo(b);
        int n = Math.max(2, (int) (len * 1.2));
        Vec3d[] bs = basis(b.subtract(a).normalize());
        ParticleEffect dust = grad(1f, 1f, 0.5f, 0.6f, 0.4f, 1f, 1.2f);
        Vec3d prev = a;
        for (int i = 1; i <= n; i++) {
            Vec3d next = a.add(b.subtract(a).multiply(i / (double) n));
            if (i < n) {
                next = next.add(bs[0].multiply((R.nextDouble() - .5) * 2 * jitter))
                           .add(bs[1].multiply((R.nextDouble() - .5) * 2 * jitter));
            }
            int steps = Math.max(1, (int) (prev.distanceTo(next) / 0.25));
            for (int k = 0; k < steps; k++) {
                Vec3d q = prev.lerp(next, k / (double) steps);
                one(w, ParticleTypes.ELECTRIC_SPARK, q.x, q.y, q.z);
                if (k % 2 == 0) one(w, dust, q.x, q.y, q.z);
            }
            prev = next;
        }
    }
}
