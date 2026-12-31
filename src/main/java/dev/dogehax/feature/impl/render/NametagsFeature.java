package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.EaglercraftGPU;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class NametagsFeature extends Feature {

    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting mobs = new BooleanSetting("Mobs", false);
    public static BooleanSetting items = new BooleanSetting("Items", true);
    public static BooleanSetting tnt = new BooleanSetting("Tnt", true);
    public static BooleanSetting ignoreSelf = new BooleanSetting("IgnoreSelf", true);
    public static BooleanSetting ignoreFriends = new BooleanSetting("IgnoreFriends", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static BooleanSetting culling = new BooleanSetting("Culling", false);
    public static DoubleSetting cullRange = new DoubleSetting("CullRange", 20, 4, 200, 1);
    public static DoubleSetting cullCount = new DoubleSetting("CullCount", 50, 1, 100, 1);
    public static DoubleSetting scale = new DoubleSetting("Scale", 1.0, 0.3, 3, 0.1);
    public static DoubleSetting nameDist = new DoubleSetting("MaxDistance", 64, 16, 256, 8);
    public static BooleanSetting showHealth = new BooleanSetting("Health", true);
    public static BooleanSetting showPing = new BooleanSetting("Ping", true);
    public static BooleanSetting showDistance = new BooleanSetting("Distance", false);
    public static BooleanSetting showItems = new BooleanSetting("ItemsOnTag", true);
    public static BooleanSetting ignoreEmptySlots = new BooleanSetting("IgnoreEmptySlots", true);
    public static BooleanSetting showItemCount = new BooleanSetting("ItemCount", true);
    public static BooleanSetting showMobHealth = new BooleanSetting("MobHealth", true);
    public static ColorSetting background = new ColorSetting("Background", 0x40000000);
    public static ColorSetting nameColor = new ColorSetting("NameColor", 0xFFFFFFFF);

    private final List<Entity> entityList = new ArrayList<>();

    public NametagsFeature() {
        super("Nametags", Category.Render, "Vanilla-style tags with health, ping and gear");
        settings.add(players);
        settings.add(mobs);
        settings.add(items);
        settings.add(tnt);
        settings.add(ignoreSelf);
        settings.add(ignoreFriends);
        settings.add(filter);
        settings.add(culling);
        settings.add(cullRange);
        settings.add(cullCount);
        settings.add(scale);
        settings.add(nameDist);
        settings.add(showHealth);
        settings.add(showPing);
        settings.add(showDistance);
        settings.add(showItems);
        settings.add(ignoreEmptySlots);
        settings.add(showItemCount);
        settings.add(showMobHealth);
        settings.add(background);
        settings.add(nameColor);
    }

    private static NametagsFeature cachedFeature;

    // called from the RenderLivingBase nameplate hook; true means the vanilla tag is suppressed
    public static boolean suppressVanilla(EntityLivingBase entity) {
        try {
            NametagsFeature f = cachedFeature;
            if (f == null) {
                dev.dogehax.DogeHax dogehax = dev.dogehax.DogeHax.INSTANCE;
                if (dogehax == null || dogehax.featureManager == null) {
                    return false;
                }
                f = dogehax.featureManager.getFeature(NametagsFeature.class);
                if (f == null) {
                    return false;
                }
                cachedFeature = f;
            }
            return f.isEnabled() && f.entitySet.contains(entity);
        } catch (Throwable t) {
            return false;
        }
    }

    private final java.util.Set<Entity> entitySet = new java.util.HashSet<>();

    private static Entity cameraEntity() {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        return view != null ? view : mc.player;
    }

    @Override
    public void onUpdate() {
        entityList.clear();
        entitySet.clear();
        tagCache.clear();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;

        double maxDistSq = nameDist.getSettingValue() * nameDist.getSettingValue();
        for (Entity e : mc.world.loadedEntityList) {
            if (e == null || e.isDead) continue;
            if (dev.dogehax.util.EntityHelper.hiddenByClient(e)) continue;
            if (e == mc.player && ignoreSelf.getSettingValue()) continue;
            // vanilla parity: no tag for the camera entity in first person
            if (e == cameraEntity() && (mc.gameSettings == null || mc.gameSettings.thirdPersonView == 0)) continue;
            if (e instanceof EntityPlayer && ignoreFriends.getSettingValue()
                    && dev.dogehax.util.EntityHelper.isFriend(e)) continue;
            boolean typeOk;
            if (!filter.filter().isOff()) {
                if (!filter.passes(e)) continue;
                typeOk = true;
            } else if (e instanceof EntityPlayer) {
                if (!players.getSettingValue()) continue;
                typeOk = true;
            } else if (e instanceof EntityItem) {
                typeOk = items.getSettingValue();
            } else if (e instanceof EntityTNTPrimed) {
                typeOk = tnt.getSettingValue();
            } else if (e instanceof EntityLivingBase) {
                typeOk = mobs.getSettingValue();
            } else {
                typeOk = false;
            }
            if (!typeOk) continue;
            if (mc.player.getDistanceSqToEntity(e) > maxDistSq) continue;
            entityList.add(e);
            entitySet.add(e);
        }
        // near-to-far, so the closest tag draws last and lands on top
        entityList.sort(Comparator.comparingDouble(mc.player::getDistanceSqToEntity));
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.getRenderManager() == null) return;
        if (tagCacheWorld != mc.world) {
            tagCacheWorld = mc.world;
            TAG_CACHE.clear(); // entities never repeat between worlds
            NAME_CACHE.clear();
        }
        if (entityList.isEmpty()) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        RenderManager rm = mc.getRenderManager();
        double camX = rm.viewerPosX, camY = rm.viewerPosY, camZ = rm.viewerPosZ;
        float viewerYaw = rm.playerViewY;
        float viewerPitch = rm.playerViewX;
        boolean frontal = rm.options == null ? false : rm.options.thirdPersonView == 2;

        int limit = culling.getSettingValue()
                        ? cullCount.getSettingValue().intValue() : entityList.size();
        limit = Math.max(0, Math.min(limit, entityList.size()));
        double cullRangeSq = cullRange.getSettingValue() * cullRange.getSettingValue();

        for (int i = limit - 1; i >= 0; i--) {
            Entity e = entityList.get(i);
            if (culling.getSettingValue()
                            && mc.player.getDistanceSqToEntity(e) > cullRangeSq) {
                continue;
            }
            try {
                drawTag(mc, e, partialTicks, camX, camY, camZ, viewerYaw, viewerPitch, frontal);
            } catch (Throwable ignored) {
            }
        }
    }

    private void drawTag(Minecraft mc, Entity e, float partialTicks, double camX, double camY, double camZ,
                    float viewerYaw, float viewerPitch, boolean frontal) {
        double ix = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks;
        double iy = e.lastTickPosY + (e.posY - e.lastTickPosY) * partialTicks;
        double iz = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks;
        // vanilla lowers the nameplate by 0.25 while sneaking
        float height = e.height + 0.5F - (e.isSneaking() ? 0.25F : 0.0F);

        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate((float) (ix - camX), (float) (iy + height - camY), (float) (iz - camZ));
            GlStateManager.rotate(-viewerYaw, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(frontal ? -viewerPitch : viewerPitch, 1.0F, 0.0F, 0.0F);
            // 0.025 is the vanilla nameplate scale: tags grow near and shrink far
            float s = 0.025F * scale.getSettingValue().floatValue();
            GlStateManager.scale(-s, -s, s);

            GlStateManager.disableLighting();
            GlStateManager.depthMask(false);
            GlStateManager.disableDepth();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                    RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);

            Tag tag = tagCache.get(e);
            if (tag == null) {
                tag = buildTag(mc, e);
                tagCache.put(e, tag);
            }
            if (tag.text != null) {
                drawPlate(mc, tag.text, tag.textColor, tag.gear, tag.extra, tag.extraColor);
            }
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
        }
    }

    // tag text, colours and gear only change between ticks, so each tag is built once per tick
    private static final class Tag {
        String text;
        int textColor;
        ItemStack[] gear;
        String extra;
        int extraColor;
    }

    private final java.util.HashMap<Entity, Tag> tagCache = new java.util.HashMap<>();

    private Tag buildTag(Minecraft mc, Entity e) {
        Tag t = new Tag();
        if (e instanceof EntityPlayer) {
            fillPlayerTag(mc, t, (EntityPlayer) e);
        } else if (e instanceof EntityItem) {
            fillItemTag(t, ((EntityItem) e).getEntityItem());
        } else if (e instanceof EntityTNTPrimed) {
            t.text = ((EntityTNTPrimed) e).getFuse() / 20.0 + "s";
            t.textColor = 0xFFFFFFFF;
            t.extraColor = 0xFFFFFFFF;
        } else if (e instanceof EntityLivingBase) {
            t.text = e.getName();
            t.textColor = 0xFFFFFFFF;
            if (showMobHealth.getSettingValue()) {
                t.extra = " " + healthString((EntityLivingBase) e);
                t.extraColor = 0xFF40FF40;
            } else {
                t.extraColor = 0xFFFFFFFF;
            }
        }
        return t;
    }

    // formatted names are costly to build; cache them per player with a one-second TTL
    private static final java.util.HashMap<EntityPlayer, Object[]> NAME_CACHE = new java.util.HashMap<>();

    // the whole per-player tag (text, extras, gear) is rebuilt at most 10x a second
    private static final java.util.HashMap<EntityPlayer, Object[]> TAG_CACHE = new java.util.HashMap<>();
    private static final ItemStack[] NO_GEAR = new ItemStack[6];
    private static final String EMPTY = "";

    private void fillPlayerTag(Minecraft mc, Tag t, EntityPlayer p) {
        long stamp = System.currentTimeMillis() / 100L;
        Object[] cache = TAG_CACHE.get(p);
        if (cache != null && ((Long) cache[0]).longValue() == stamp) {
            t.text = (String) cache[1];
            t.textColor = ((Integer) cache[2]).intValue();
            t.extra = (String) cache[3];
            t.extraColor = ((Integer) cache[4]).intValue();
            t.gear = (ItemStack[]) cache[5];
            return;
        }
        fillPlayerTag0(mc, t, p);
        TAG_CACHE.put(p, new Object[] { Long.valueOf(stamp), t.text,
                Integer.valueOf(t.textColor), t.extra == null ? EMPTY : t.extra,
                Integer.valueOf(t.extraColor), t.gear == null ? NO_GEAR : t.gear });
        if (TAG_CACHE.size() > 128) TAG_CACHE.clear(); // bounded by players anyway
    }

    private void fillPlayerTag0(Minecraft mc, Tag t, EntityPlayer p) {
        long stamp = System.currentTimeMillis() / 1000L;
        Object[] cached = NAME_CACHE.get(p);
        if (cached == null || ((Long) cached[0]).longValue() != stamp) {
            if (NAME_CACHE.size() > 256) {
                NAME_CACHE.clear();
            }
            cached = new Object[]{Long.valueOf(stamp), p.getDisplayName().getFormattedText()};
            NAME_CACHE.put(p, cached);
        }
        t.text = (String) cached[1];
        t.textColor = nameColor.getSettingValue();
        String ping = "";
        if (showPing.getSettingValue()) {
            try {
                int pt = mc.getConnection().getPlayerInfo(p.getUniqueID()).getResponseTime();
                ping = " " + pt + "ms";
            } catch (Throwable ignored) {
            }
        }
        String dist = showDistance.getSettingValue()
                        ? " " + (int) Math.round(Math.sqrt(mc.player.getDistanceSqToEntity(p))) + "m" : "";
        String health = showHealth.getSettingValue() ? " " + healthString(p) : "";
        t.extra = health + ping + dist;
        t.extraColor = healthColor(p.getHealth(), p.getMaxHealth());

        if (showItems.getSettingValue()) {
            ItemStack[] gear = new ItemStack[] {
                    p.getItemStackFromSlot(EntityEquipmentSlot.HEAD),
                    p.getItemStackFromSlot(EntityEquipmentSlot.CHEST),
                    p.getItemStackFromSlot(EntityEquipmentSlot.LEGS),
                    p.getItemStackFromSlot(EntityEquipmentSlot.FEET),
                    p.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                    p.getItemStackFromSlot(EntityEquipmentSlot.OFFHAND)
            };
            if (ignoreEmptySlots.getSettingValue()) {
                boolean any = false;
                for (ItemStack st : gear) {
                    if (st != null && !st.func_190926_b()) { any = true; break; }
                }
                if (!any) gear = null;
            }
            t.gear = gear;
        }
    }

    private void fillItemTag(Tag t, ItemStack stack) {
        if (stack == null || stack.func_190926_b()) return;
        t.text = stack.getDisplayName();
        t.textColor = 0xFFFFFFFF;
        if (showItemCount.getSettingValue() && stack.func_190916_E() > 1) {
            t.extra = " x" + stack.func_190916_E();
            t.extraColor = 0xFFAAAAAA;
        }
    }

    private void drawPlate(Minecraft mc, String text, int textColor, ItemStack[] gear,
                    String extra, int extraColor) {
        FontRenderer font = mc.fontRendererObj;
        int textW = font.getStringWidth(text);
        int extraW = extra == null ? 0 : font.getStringWidth(extra);
        int textWidth = textW + extraW;
        int half = Math.max(textWidth, gearWidth(gear)) / 2 + 2;

        int bg = background.getSettingValue();
        if ((bg >>> 24) != 0) {
            GlStateManager.disableTexture2D();
            GlStateManager.enableBlend();
            try {
                Tessellator tessellator = Tessellator.getInstance();
                WorldRenderer buffer = tessellator.getBuffer();
                float a = (bg >>> 24 & 255) / 255.0F;
                float r = (bg >> 16 & 255) / 255.0F;
                float g = (bg >> 8 & 255) / 255.0F;
                float b = (bg & 255) / 255.0F;
                buffer.begin(RealOpenGLEnums.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                buffer.pos(-half, -1, 0).color(r, g, b, a).endVertex();
                buffer.pos(-half, 8, 0).color(r, g, b, a).endVertex();
                buffer.pos(half, 8, 0).color(r, g, b, a).endVertex();
                buffer.pos(half, -1, 0).color(r, g, b, a).endVertex();
                tessellator.draw();
            } finally {
                GlStateManager.enableTexture2D();
            }
        }

        int x = -textWidth / 2;
        GlStateManager.enableBlend();
        font.drawStringWithShadow(text, x, 0, textColor);
        x += textW;
        if (extra != null && !extra.isEmpty()) {
            font.drawStringWithShadow(extra, x, 0, extraColor);
            x += extraW;
        }

        if (gear != null) {
            int slots = 0;
            for (ItemStack st : gear) {
                if (st == null || st.func_190926_b()) continue;
                slots++;
            }
            if (slots > 0) {
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.enableDepth();
                    GlStateManager.enableRescaleNormal();
                    EaglercraftGPU.glNormal3f(0F, 1F, 0F);
                    RenderHelper.enableGUIStandardItemLighting();
                    int totalW = (slots - 1) * 18;
                    int sx = -totalW / 2;
                    int used = 0;
                    for (ItemStack st : gear) {
                        if (st == null || st.func_190926_b()) continue;
                        int ix = sx + used * 18;
                        used++;
                        // RenderItem pushes items 150 + zLevel into the depth plane; cancel it or items float blocks off the tag
                        GlStateManager.pushMatrix();
                        try {
                            GlStateManager.translate(0F, 0F, -150.0F - mc.getRenderItem().zLevel);
                            mc.getRenderItem().renderItemAndEffectIntoGUI(st, ix, 10);
                        } finally {
                            GlStateManager.popMatrix();
                        }
                        mc.getRenderItem().renderItemOverlays(mc.fontRendererObj, st, ix, 10);
                    }
                    RenderHelper.disableStandardItemLighting();
                    GlStateManager.disableRescaleNormal();
                } finally {
                    GlStateManager.popMatrix();
                    GlStateManager.disableDepth();
                    GlStateManager.enableAlpha();
                }
            }
        }
    }

    private int gearWidth(ItemStack[] gear) {
        if (gear == null) return 0;
        int n = 0;
        for (ItemStack s : gear) {
            if (s != null && !s.func_190926_b()) n++;
        }
        return n > 0 ? n * 18 : 0;
    }

    private static String healthString(EntityLivingBase e) {
        float hp = e.getHealth();
        int whole = (int) hp;
        int frac = (int) ((hp - whole) * 10.0F);
        return whole + "." + frac;
    }

    private static int healthColor(float hp, float max) {
        float ratio = max <= 0 ? 1 : hp / max;
        if (ratio > 0.65F) return 0xFF40FF40;
        if (ratio > 0.32F) return 0xFFFFAA00;
        return 0xFFFF4040;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        entityList.clear();
        entitySet.clear();
        tagCache.clear();

        TAG_CACHE.clear(); // never serve stale tags from a previous session
    }

    // the world TAG_CACHE/NAME_CACHE were filled in; cleared on swap
    private Object tagCacheWorld;

    @Override
    public void onWorldUnload() {
        tagCacheWorld = null;
    }
}
