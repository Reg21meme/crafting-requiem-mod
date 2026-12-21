package com.reg21meme.jojo.client;

import com.reg21meme.jojo.ModColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * A drop of blood (Bleeding, and the Donut Punch's spray): it clings for a moment, falls, and splashes where
 * it lands. Drawn with vanilla's drip sprites (hang, fall, land), tinted blood red.
 */
public class BleedDripParticle extends TextureSheetParticle {
    private static final float GRAVITY = 0.04f;
    private final SpriteSet sprites;
    private int clingTicks;
    private boolean landed;

    protected BleedDripParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        setSize(0.01f, 0.01f);
        int colour = ModColors.BLEED_DRIP;
        setColor((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f);
        xd = yd = zd = 0;
        gravity = 0f;
        clingTicks = 2 + random.nextInt(6);
        lifetime = 60;
        setSprite(sprites.get(0, 2));
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (landed) {
            return;
        }
        if (clingTicks > 0) {
            if (--clingTicks == 0) {
                setSprite(sprites.get(1, 2)); // lets go and falls
            }
            return;
        }
        yd -= GRAVITY;
        move(xd, yd, zd);
        xd *= 0.98;
        zd *= 0.98;
        if (onGround) {
            landed = true;
            setSprite(sprites.get(2, 2));
            lifetime = age + 8;
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new BleedDripParticle(level, x, y, z, sprites);
        }
    }
}
