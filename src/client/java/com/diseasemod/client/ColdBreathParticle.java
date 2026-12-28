package com.diseasemod.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** Собственное пиксельное облачко морозного пара изо рта в холодных биомах. */
public class ColdBreathParticle extends SingleQuadParticle {
    private final float baseSize;

    protected ColdBreathParticle(ClientLevel level, double x, double y, double z,
                                 double xd, double yd, double zd, TextureAtlasSprite sprite) {
        super(level, x, y, z, xd, yd, zd, sprite);
        this.gravity = -0.015f;
        this.hasPhysics = false;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.baseSize = 0.085f + this.random.nextFloat() * 0.025f;
        this.quadSize = this.baseSize;
        this.lifetime = 22 + this.random.nextInt(10);
        this.alpha = 0.72f;
    }

    @Override
    public void tick() {
        super.tick();
        float progress = this.age / (float) Math.max(1, this.lifetime);
        this.xd *= 0.94;
        this.zd *= 0.94;
        this.quadSize = this.baseSize * (1.0f + progress * 0.65f);
        this.alpha = 0.72f * (1.0f - progress * progress);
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
            return new ColdBreathParticle(level, x, y, z, xd, yd, zd, this.sprites.get(random));
        }
    }
}
