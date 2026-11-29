package com.github.tc4auto.client;

import java.lang.reflect.Method;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.0.11b：<b>复用本体的像素贴图绘制</b>。
 *
 * <p><b>为什么不用自己画多边形</b>：</p>
 * <ul>
 *   <li>本体的研究台格子是<b>像素贴图</b> ——
 *       普通格 {@code gui/hex1.png}（alpha 0.25）、
 *       选中格 {@code gui/hex2.png}（不透明）；
 *       格子中心的圆点是 {@code PARTICLES} 贴图取中心一小块 UV。</li>
 *   <li>我们用 {@code fill()} 画矢量多边形 → 边缘没有像素画质感，
 *       玩家反馈「格子的像素点太低，完全看不出是像素的感觉」。</li>
 * </ul>
 *
 * <p><b>做法</b>：反射调用本体的私有静态方法
 * {@code ResearchTableScreen.texture(String)} 和
 * {@code ResearchTableScreen.uvQuad(...)} ——
 * 直接借用本体的贴图与渲染路径，<b>拿到 100% 原版观感</b>，
 * 而且贴图随本体资源包一起更新，我们不用维护任何图片。</p>
 *
 * <p><b>降级</b>：本体改方法名 / 贴图缺失时，
 * {@link #available()} 返回 {@code false}，调用方退回矢量多边形绘制，
 * 不会崩也不会白屏。</p>
 */
public final class VanillaCellPainter {
   /** 本体 {@code texture(String)}。 */
   private static Method textureMethod;
   /** 本体 {@code uvQuad(GuiGraphics, ResourceLocation, double, double, float, float, float, float, float, float, int, float, boolean)}。 */
   private static Method uvQuadMethod;
   /** 探针结果：本体方法找得到吗。 */
   private static Boolean available;

   private VanillaCellPainter() {
   }

   /**
    * 本体绘制方法是否可用。
    */
   public static synchronized boolean available() {
      if (available != null) {
         return available;
      }

      try {
         Class<?> screen = Class.forName("tc4revival.client.ResearchTableScreen");

         textureMethod = screen.getDeclaredMethod("texture", String.class);
         textureMethod.setAccessible(true);

         uvQuadMethod = screen.getDeclaredMethod(
            "uvQuad",
            GuiGraphics.class,
            ResourceLocation.class,
            double.class, double.class,
            float.class, float.class,
            float.class, float.class, float.class, float.class,
            int.class, float.class, boolean.class
         );
         uvQuadMethod.setAccessible(true);

         available = Boolean.TRUE;

         // 1.0.11b：<b>打一条日志</b>，玩家报「格子没像素感」时
         // 能立刻确认我们到底走的哪条路线（贴图 vs 降级）。
         com.github.tc4auto.TC4AutoResearch.LOGGER.info(
            "[TC4Auto] 轨迹格子绘制：使用本体像素贴图（gui/hex1、gui/hex2）"
         );
      } catch (ReflectiveOperationException | RuntimeException e) {
         available = Boolean.FALSE;

         com.github.tc4auto.TC4AutoResearch.LOGGER.warn(
            "[TC4Auto] 轨迹格子绘制：本体方法不可用（{}），退回矢量多边形",
            e.toString()
         );
      }

      return available;
   }

   /**
    * 取本体的贴图资源位置。
    *
    * @param path 本体风格路径（如 {@code "gui/hex1"}）
    * @return 贴图位置；失败返回 {@code null}
    */
   public static ResourceLocation texture(String path) {
      if (!available()) {
         return null;
      }

      try {
         Object o = textureMethod.invoke(null, path);
         return o instanceof ResourceLocation rl ? rl : null;
      } catch (ReflectiveOperationException | RuntimeException e) {
         return null;
      }
   }

   /**
    * 用本体贴图画一个矩形（本体 {@code uvQuad} 的完整参数）。
    *
    * @param g      图形上下文
    * @param tex    贴图
    * @param x      左上角 x
    * @param y      左上角 y
    * @param w      宽
    * @param h      高
    * @param uMin   U 下界
    * @param uMax   U 上界
    * @param vMin   V 下界
    * @param vMax   V 上界
    * @param color  颜色（ARGB）
    * @param alpha  整体透明度 0..1
    * @param glow   是否走发光混合
    * @return 是否画成功
    */
   public static boolean uvQuad(
      GuiGraphics g, ResourceLocation tex,
      double x, double y,
      float w, float h,
      float uMin, float uMax, float vMin, float vMax,
      int color, float alpha, boolean glow
   ) {
      if (!available() || tex == null || g == null) {
         return false;
      }

      try {
         uvQuadMethod.invoke(
            null, g, tex, x, y, w, h,
            uMin, uMax, vMin, vMax, color, alpha, glow
         );
         return true;
      } catch (ReflectiveOperationException | RuntimeException e) {
         return false;
      }
   }

   /**
    * 画一个<b>普通格子框</b>（本体 {@code gui/hex1}，alpha 0.25）。
    *
    * <p>本体调用：
    * {@code uvQuad(g, texture("gui/hex1"), x, y, 16, 16, 0, 0, 1, 1, 0xFFFFFF, 0.25f, false)}
    * —— <b>x/y 是轮廓原点</b>，16×16 覆盖 {@code [x, x+16]}。</p>
    *
    * @param g   图形上下文
    * @param ox  格子轮廓原点 x
    * @param oy  格子轮廓原点 y
    * @param c   颜色（ARGB）
    * @return 是否画成功
    */
   public static boolean drawPlainCell(GuiGraphics g, double ox, double oy, int c) {
      if (!texturesReady()) {
         return false;
      }

      return uvQuad(
         g, texture("gui/hex1"),
         ox, oy, 16.0F, 16.0F,
         0.0F, 0.0F, 1.0F, 1.0F,
         c, 0.25F, false
      );
   }

   /**
    * 画一个<b>高亮格子框</b>（本体 {@code gui/hex2}，不透明）。
    *
    * <p>本体调用：
    * {@code uvQuad(g, texture("gui/hex2"), x, y, 16, 16, 0, 0, 1, 1, 0xFFFFFF, 1.0f, false)}</p>
    *
    * @param g   图形上下文
    * @param ox  格子轮廓原点 x
    * @param oy  格子轮廓原点 y
    * @param c   颜色（ARGB）
    * @return 是否画成功
    */
   public static boolean drawHighlightCell(GuiGraphics g, double ox, double oy, int c) {
      if (!texturesReady()) {
         return false;
      }

      return uvQuad(
         g, texture("gui/hex2"),
         ox, oy, 16.0F, 16.0F,
         0.0F, 0.0F, 1.0F, 1.0F,
         c, 1.0F, false
      );
   }

   /**
    * 贴图是否真的存在（否则画出来是洋红色）。
    *
    * <p>本体的 {@code hex1}/{@code hex2} 在 <b>外部资源包</b>里 ——
    * 本体 jar 本身不带。玩家环境有（本体自己就在用），
    * 但如果缺失，我们就不该用贴图路线（否则整片洋红）。</p>
    *
    * <p><b>检查时机</b>：{@code TextureManager} 里没这个贴图，
    * 通常意味着「还没加载」而不是「不存在」——
    * 所以这里只做<b>保守判断</b>：查到有就用贴图路线，
    * 查不到就退矢量路线。宁可保守，也不要画一屏洋红。</p>
    */
   public static boolean textureExists(String path) {
      ResourceLocation rl = texture(path);

      if (rl == null) {
         return false;
      }

      try {
         return Minecraft.getInstance().getTextureManager().getTexture(rl) != null;
      } catch (RuntimeException e) {
         return false;
      }
   }

   /**
    * 两张本体格子贴图是否都可用。
    *
    * <p><b>缓存 + 定期重试</b>：贴图是异步加载的，
    * 第一次查可能还没到 —— 如果就此判定「没有」并永久缓存，
    * 轨迹就永远只能退回矢量多边形了。</p>
    *
    * <p>所以查到没有时，<b>过 120 帧再试一次</b>，
    * 给异步加载留出时间；一旦查到就永久缓存。</p>
    */
   private static Boolean texturesReady;
   /** 上次重试时的游戏帧数。 */
   private static int lastRetryFrame = -1000;

   /**
    * 本体格子贴图是否可用。
    *
    * @return 可用时 {@code true}
    */
   public static synchronized boolean texturesReady() {
      if (texturesReady != null) {
         return texturesReady;
      }

      int frame = 0;

      try {
         frame = (int) Minecraft.getInstance().getFrameTime();
      } catch (RuntimeException e) {
         // 游戏还没起来 —— 当作还没就绪
      }

      // 距上次重试不足 120 帧就先不查（避免每帧都去问）
      if (frame - lastRetryFrame < 120) {
         return false;
      }

      lastRetryFrame = frame;

      boolean ok = textureExists("gui/hex1") && textureExists("gui/hex2");
      texturesReady = ok;

      if (!ok) {
         com.github.tc4auto.TC4AutoResearch.LOGGER.info(
            "[TC4Auto] 本体格子贴图尚未就绪，轨迹格子先退回矢量多边形（稍后重试）"
         );
      } else {
         com.github.tc4auto.TC4AutoResearch.LOGGER.info(
            "[TC4Auto] 本体格子贴图已就绪，轨迹格子使用原版像素贴图"
         );
      }

      return ok;
   }
}
