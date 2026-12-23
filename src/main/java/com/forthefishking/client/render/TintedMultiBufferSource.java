package com.forthefishking.client.render;

import com.forthefishking.core.FishVariant;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * 1.19.2 Forge {@link MultiBufferSource} wrapper applying realistic & fantasy {@link FishVariant}
 * coloration, pearl-white overlay blending, subtle animated sheen, and emissive lighting boost.
 */
public final class TintedMultiBufferSource implements MultiBufferSource {
    private final MultiBufferSource delegate;
    private final float mulR;
    private final float mulG;
    private final float mulB;
    private final int overlayU;
    private final int overlayV;
    private final boolean overrideOverlay;
    private final boolean emissiveBoost;

    private TintedMultiBufferSource(
            MultiBufferSource delegate,
            float mulR,
            float mulG,
            float mulB,
            float whiteOverlay,
            boolean emissiveBoost
    ) {
        this.delegate = delegate;
        this.mulR = mulR;
        this.mulG = mulG;
        this.mulB = mulB;
        this.overrideOverlay = whiteOverlay > 0.001f;
        this.overlayU = OverlayTexture.u(Mth.clamp(whiteOverlay, 0.0f, 0.85f));
        this.overlayV = OverlayTexture.v(false);
        this.emissiveBoost = emissiveBoost;
    }

    public static MultiBufferSource wrapIfNeeded(MultiBufferSource delegate, FishVariant variant, float animTimeTicks) {
        if (variant == null || !variant.hasVisualTint()) {
            return delegate;
        }
        float r = variant.tintR();
        float g = variant.tintG();
        float b = variant.tintB();
        float white = variant.whiteOverlay();

        if (variant == FishVariant.STARLIGHT) {
            float wave = 0.5f + 0.5f * Mth.sin(animTimeTicks * 0.07f);
            r = Mth.lerp(wave, 0.72f, 0.96f);
            g = Mth.lerp(wave, 0.88f, 0.84f);
            b = 1.00f;
            white = Mth.lerp(wave, 0.18f, 0.30f);
        } else if (variant == FishVariant.CELESTIAL) {
            float pulse = 0.5f + 0.5f * Mth.sin(animTimeTicks * 0.09f);
            r = 1.00f;
            g = Mth.lerp(pulse, 0.88f, 0.97f);
            b = Mth.lerp(pulse, 0.56f, 0.78f);
            white = Mth.lerp(pulse, 0.36f, 0.52f);
        } else if (variant == FishVariant.ABYSSAL) {
            float pulse = 0.5f + 0.5f * Mth.sin(animTimeTicks * 0.06f);
            r = Mth.lerp(pulse, 0.46f, 0.64f);
            g = Mth.lerp(pulse, 0.30f, 0.42f);
            b = Mth.lerp(pulse, 0.82f, 0.98f);
        }

        return new TintedMultiBufferSource(delegate, r, g, b, white, variant.emissiveBoost());
    }

    public static int adjustPackedLight(int packedLight, FishVariant variant) {
        if (variant != null && variant.emissiveBoost()) {
            return LightTexture.FULL_BRIGHT;
        }
        return packedLight;
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        return new TintedVertexConsumer(delegate.getBuffer(renderType));
    }

    private final class TintedVertexConsumer implements VertexConsumer {
        private final VertexConsumer inner;

        private TintedVertexConsumer(VertexConsumer inner) {
            this.inner = inner;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            inner.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            int nr = Mth.clamp(Math.round(red * mulR), 0, 255);
            int ng = Mth.clamp(Math.round(green * mulG), 0, 255);
            int nb = Mth.clamp(Math.round(blue * mulB), 0, 255);
            inner.color(nr, ng, nb, alpha);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            inner.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            if (overrideOverlay) {
                inner.overlayCoords(overlayU, overlayV);
            } else {
                inner.overlayCoords(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            if (emissiveBoost) {
                inner.uv2(240, 240);
            } else {
                inner.uv2(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            inner.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            inner.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
            int nr = Mth.clamp(Math.round(red * mulR), 0, 255);
            int ng = Mth.clamp(Math.round(green * mulG), 0, 255);
            int nb = Mth.clamp(Math.round(blue * mulB), 0, 255);
            inner.defaultColor(nr, ng, nb, alpha);
        }

        @Override
        public void unsetDefaultColor() {
            inner.unsetDefaultColor();
        }
    }
}
