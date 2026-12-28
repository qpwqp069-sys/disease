package com.diseasemod.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** Собственная пиксельная капля крови для кровотечения при Гемофилии. */
public class BloodDropParticle extends SingleQuadParticle {
    private final float baseSize;

    protected BloodDropParticle(ClientLevel level, double x, double y, double z,
                                double xd, double yd, double zd, TextureAtlasSprite sprite) {
        super(level, x, y, z, xd, yd, zd, sprite);
        this.gravity = 0.75f;
        this.hasPhysics = true;
        this.xd = xd * 0.4;
        this.yd = yd * 0.25 + 0.02;
        this.zd = zd * 0.4;
        this.baseSize = 0.09f + this.random.nextFloat() * 0.04f;
        this.quadSize = this.baseSize;
        this.lifetime = 16 + this.random.nextInt(10);
        this.alpha = 0.96f;
    }

    @Override
    public void tick() {
        super.tick();
        float progress = this.age / (float) Math.max(1, this.lifetime);
        this.quadSize = this.baseSize * (1.0f - progress * 0.35f);
        this.alpha = progress > 0.65f ? Math.max(0f, 1.0f - (progress - 0.65f) / 0.35f) : 0.96f;
        if (this.onGround) {
            this.xd *= 0.5;
            this.zd *= 0.5;
        }
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xd, double yd, double zd, RandomSource random) {
            return new BloodDropParticle(level, x, y, z, xd, yd, zd, this.sprites.get(random));
        }
    }
}
