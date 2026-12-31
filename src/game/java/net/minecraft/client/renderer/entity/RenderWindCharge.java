package net.minecraft.client.renderer.entity;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.minecraft.client.renderer.Tessellator;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.projectile.EntityWindCharge;
import net.minecraft.util.ResourceLocation;

// DogeHax: renders the wind charge as a billboard with the 26.4 pack texture
public class RenderWindCharge extends Render<EntityWindCharge> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/projectiles/wind_charge.png");

    public RenderWindCharge(RenderManager renderManagerIn) {
        super(renderManagerIn);
    }

    @Override
    public void doRender(EntityWindCharge entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y, (float) z);
        // face the camera like any projectile billboard
        GlStateManager.rotate(-this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((float) (this.renderManager.options.thirdPersonView == 2 ? -1 : 1)
                * this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);

        this.bindTexture(TEXTURE);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        GlStateManager.disableLighting();

        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getBuffer();
        buffer.begin(RealOpenGLEnums.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        float s = 0.3F; // gust ball size, roughly the modern projectile
        buffer.pos(-s, -s, 0.0D).tex(0.0D, 1.0D).color(1F, 1F, 1F, 1F).endVertex();
        buffer.pos(-s, s, 0.0D).tex(0.0D, 0.0D).color(1F, 1F, 1F, 1F).endVertex();
        buffer.pos(s, s, 0.0D).tex(1.0D, 0.0D).color(1F, 1F, 1F, 1F).endVertex();
        buffer.pos(s, -s, 0.0D).tex(1.0D, 1.0D).color(1F, 1F, 1F, 1F).endVertex();
        tessellator.draw();

        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityWindCharge entity) {
        return TEXTURE;
    }
}
