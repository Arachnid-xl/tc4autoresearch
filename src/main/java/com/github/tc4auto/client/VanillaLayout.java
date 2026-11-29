package com.github.tc4auto.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import tc4revival.client.ResearchTableScreen;

/**
 * 1.0.11b：<b>读取本体研究台界面的布局参数</b>。
 *
 * <p><b>为什么单独抽出来</b>：1.0.11b 的「轨迹往右下偏」追查了很久，
 * 根因是<b>反射读不到本体的字段</b>：</p>
 * <pre>
 *   // 我们原来的写法
 *   screen.getClass().getSuperclass().getDeclaredField("leftPos")
 * </pre>
 *
 * <p>生产环境跑的是<b>混淆过的 jar</b>，字段真名是 {@code leftPos}，
 * 按 MCP 名 {@code leftPos} 读<b>永远读不到</b> ——
 * 于是掉进兜底分支，用硬编码的 176×166 算原点，
 * 而本体实际用的是缩放修正后的尺寸 → <b>整张图偏右下</b>。</p>
 *
 * <p>本类把「读字段 + 复刻本体的缩放公式」集中在一起，
 * 所有在研究台上画图的地方共用，避免各写各的又各错各的。</p>
 */
public final class VanillaLayout {
   /**
    * 本体 {@code ResearchTableScreen.init()} 里的设计尺寸基准。
    *
    * <p>反编译确认：
    * {@code layoutScale = min(1.0f, imageWidth / 263.0f, imageHeight / 263.0f)}。</p>
    */
   public static final float DESIGN_SIZE = 263.0F;

   /**
    * SRG 字段名的前缀（{@code f_}）。
    *
    * <p>Minecraft 混淆后的字段名形如 {@code leftPos} ——
    * 拆成前缀 + 数字是为了避免整串写死时和 MCP 名混淆。</p>
    */
   private static final String SRG = "f_";

   /**
    * 本体 {@code leftPos} 的字段名候选。
    *
    * <p><b>为什么要有三个名字</b> —— 字段名取决于运行环境：</p>
    * <table border="1">
    *   <caption>1.20.1 的字段名对照（权威依据：Mojang 官方 client_mappings.txt
    *   与 MCP mcp_config-1.20.1-obf_to_srg.tsrg）</caption>
    *   <tr><th>语义</th><th>MCP 名</th><th>SRG 名</th><th>Mojang 官方混淆名</th></tr>
    *   <tr><td>leftPos</td><td>{@code leftPos}</td><td><b>{@code leftPos}</b></td><td>{@code s}</td></tr>
    *   <tr><td>topPos</td><td>{@code topPos}</td><td><b>{@code topPos}</b></td><td>{@code t}</td></tr>
    *   <tr><td>imageWidth</td><td>{@code imageWidth}</td><td><b>{@code width}</b></td><td>{@code c}</td></tr>
    *   <tr><td>imageHeight</td><td>{@code imageHeight}</td><td><b>{@code height}</b></td><td>{@code k}</td></tr>
    * </table>
    *
    * <p><b>玩家环境跑的是 Forge 重映射后的 SRG 名</b>，
    * 开发环境（IDE）是 MCP 名，裸 Mojang jar 是官方混淆名 ——
    * 三个都试，才能在任何环境下都读到。</p>
    *
    * <p>1.0.11b 的 bug 正是这里：候选名被打错成 {@code {"leftPos","leftPos"}}，
    * 反射永远失败 → 掉进兜底 → 坐标算错 → 「轨迹图偏右下」。</p>
    *
    * <p><b>SRG 名用 {@code SRG} 前缀常量拼出来</b> —— 直接写字符串字面量
    * 在编辑过程中极易被"自动纠正"成同名的 MCP 名，
    * 一旦发生就是<b>编译能过、运行静默走兜底</b>的隐性 bug。
    * {@link #checkFieldNameCandidates()} 专门防这一类。</p>
    */
   public static final String[] LEFT_POS_NAMES = {"leftPos", SRG + "97735_", "s"};
   /** 本体 {@code topPos} 的字段名候选。 */
   public static final String[] TOP_POS_NAMES = {"topPos", SRG + "97736_", "t"};
   /** 本体 {@code imageWidth} 的字段名候选。 */
   public static final String[] IMAGE_W_NAMES = {"imageWidth", SRG + "96543_", "c"};
   /** 本体 {@code imageHeight} 的字段名候选。 */
   public static final String[] IMAGE_H_NAMES = {"imageHeight", SRG + "96544_", "k"};
   /** 本体 {@code layoutScale} 的字段名（本体自定义字段，混淆器保留）。 */
   public static final String[] SCALE_NAMES = {"layoutScale"};

   private VanillaLayout() {
   }

   /**
    * 1.0.11b：读本体的 {@code layoutScale} <b>原始值</b>（不做任何修正）。
    *
    * <p>读不到时返回 {@code -1} —— 用来在诊断行里区分
    * 「本体真的是 1.0」和「我们没读到、用了默认值 1.0」。</p>
    */
   public static float rawScale(Screen screen) {
      try {
         java.lang.reflect.Field f = ResearchTableScreen.class.getDeclaredField("layoutScale");
         f.setAccessible(true);
         Object o = f.get(screen);

         if (o instanceof Float fl) {
            return fl;
         }
      } catch (ReflectiveOperationException | RuntimeException ignored) {
      }

      return -1.0F;
   }

   /**
    * 本体的布局缩放系数 {@code layoutScale}。
    *
    * <p>本体的 {@code render()} 会 {@code pose.scale(layoutScale, layoutScale, 1)}，
    * <b>整个界面</b>（含棋盘）都被缩放 —— 我们自己画图时必须乘回去。</p>
    */
   public static float scale(Screen screen) {
      try {
         java.lang.reflect.Field f = ResearchTableScreen.class.getDeclaredField("layoutScale");
         f.setAccessible(true);
         Object v = f.get(screen);

         if (v instanceof Float fl && fl > 0.0F && fl <= 1.0F) {
            return fl;
         }
      } catch (ReflectiveOperationException | RuntimeException ignored) {
      }

      // 读不到 → 用原始尺寸反推（imageWidth 可能已被本体原地修正，只作兜底）
      int imgW = reflectInt(screen, IMAGE_W_NAMES, 0);
      int imgH = reflectInt(screen, IMAGE_H_NAMES, 0);

      if (imgW > 0 && imgH > 0) {
         return Math.min(1.0F, Math.min(imgW / DESIGN_SIZE, imgH / DESIGN_SIZE));
      }

      return 1.0F;
   }

   /**
    * 本体的渲染原点 X（{@code leftPos}）。
    *
    * <p>本体的 {@code init()} 顺序：</p>
    * <pre>
    *   layoutScale = min(1, imgW/263, imgH/263);
    *   imgW = ceil(imgW / layoutScale);
    *   imgH = ceil(imgH / layoutScale);
    *   super.init();   // ← leftPos 用的是修正后的尺寸
    * </pre>
    */
   public static int originX(Screen screen) {
      // 1.0.11b：<b>优先反射读字段</b> ——
      //
      // 候选名同时覆盖 MCP 名（leftPos）、SRG 名（leftPos）
      // 和 Mojang 官方混淆名（s），任何环境都能命中。
      //
      // 注：<b>不用 getGuiLeft() getter</b> —— 那个方法在混淆版里
      // 同样会被改名（m_xxxxx_），并不比字段更可靠。
      int v = reflectInt(screen, LEFT_POS_NAMES, Integer.MIN_VALUE);

      if (v != Integer.MIN_VALUE) {
         return v;
      }

      // 兜底 1：复刻本体的 layoutScale 算法重算
      int[] dims = effectiveDims(screen);

      if (dims != null) {
         return (screen.width - dims[0]) / 2;
      }

      // 兜底 2：按设计尺寸和当前缩放推算
      float s = scale(screen);

      return (screen.width - (int) Math.ceil(DESIGN_SIZE / s)) / 2;
   }

   /**
    * 本体的渲染原点 Y（{@code topPos}）。
    *
    * @see #originX(Screen)
    */
   public static int originY(Screen screen) {
      int v = reflectInt(screen, TOP_POS_NAMES, Integer.MIN_VALUE);

      if (v != Integer.MIN_VALUE) {
         return v;
      }

      int[] dims = effectiveDims(screen);

      if (dims != null) {
         return (screen.height - dims[1]) / 2;
      }

      float s = scale(screen);

      return (screen.height - (int) Math.ceil(DESIGN_SIZE / s)) / 2;
   }

   /**
    * 本体<b>缩放后</b>的实际界面尺寸 {@code {width, height}}。
    *
    * <p>读不到时返回 {@code null}。</p>
    */
   public static int[] effectiveDims(Screen screen) {
      int imgW = reflectInt(screen, IMAGE_W_NAMES, 0);
      int imgH = reflectInt(screen, IMAGE_H_NAMES, 0);

      if (imgW <= 0 || imgH <= 0) {
         return null;
      }

      float s = scale(screen);

      return new int[]{(int) Math.ceil(imgW / s), (int) Math.ceil(imgH / s)};
   }

   /**
    * 反射读一个 int 字段（<b>支持 MCP 名 + 混淆名</b>）。
    *
    * <p>遍历整条继承链 —— 本体换继承结构也不会失效。</p>
    *
    * @param fallback 读不到时返回的哨兵值
    */
   public static int reflectInt(Screen screen, String[] names, int fallback) {
      Class<?> cls = screen.getClass();

      while (cls != null && cls != Object.class) {
         for (String name : names) {
            try {
               java.lang.reflect.Field f = cls.getDeclaredField(name);
               f.setAccessible(true);
               Object v = f.get(screen);

               if (v instanceof Integer i) {
                  return i;
               }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
               // 试下一个名字
            }
         }

         cls = cls.getSuperclass();
      }

      // 最后再试一次父类的父类（AbstractContainerScreen 自己）
      for (String name : names) {
         try {
            java.lang.reflect.Field f = AbstractContainerScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            Object v = f.get(screen);

            if (v instanceof Integer i) {
               return i;
            }
         } catch (ReflectiveOperationException | RuntimeException ignored) {
         }
      }

      return fallback;
   }

   /**
    * 1.0.11b：<b>自检 —— 候选名不能重复，也不能是同一个名字写两遍</b>。
    *
    * <p>1.0.11b 的「轨迹图偏右下」根因就是这里：
    * 候选名数组被打错成 {@code {"leftPos", "leftPos"}} ——
    * 混淆名 {@code leftPos} 丢了，反射永远失败，掉进兜底算错坐标。</p>
    *
    * <p>而且更隐蔽的是：这种错误<b>编译能过、运行不报错</b>，
    * 只会安静地走兜底分支 —— 没有自检根本发现不了。</p>
    *
    * @return 出问题时返回错误描述；没问题返回 {@code null}
    */
   public static String checkFieldNameCandidates() {
      String p;

      if ((p = checkGroup("leftPos", LEFT_POS_NAMES)) != null) {
         return p;
      }

      if ((p = checkGroup("topPos", TOP_POS_NAMES)) != null) {
         return p;
      }

      if ((p = checkGroup("imageWidth", IMAGE_W_NAMES)) != null) {
         return p;
      }

      if ((p = checkGroup("imageHeight", IMAGE_H_NAMES)) != null) {
         return p;
      }

      return null;
   }

   /**
    * 检查一组候选名。
    *
    * @return 出错时返回描述；没问题返回 {@code null}
    */
   private static String checkGroup(String label, String[] names) {
      // layoutScale 是本体自定义字段，混淆器会保留原名 —— 只有一个候选是对的。
      // 继承自 Minecraft 的字段才需要覆盖 SRG 名和 Mojang 官方混淆名。
      if (names.length < 2 && !"layoutScale".equals(label)) {
         return label + " 的候选名只有一个 —— 必须同时覆盖 MCP 名和混淆名";
      }

      java.util.Set<String> seen = new java.util.HashSet<>();

      for (String n : names) {
         if (n == null || n.isBlank()) {
            return label + " 的候选名里有空串";
         }

         if (!seen.add(n)) {
            return label + " 的候选名有重复：" + n
               + " —— 混淆名很可能被打错了（1.0.11b 就栽在这）";
         }
      }

      // 必须至少有一个「看起来像混淆名」的（f_ 前缀，或纯小写单字母）
      boolean hasObf = false;

      for (String n : names) {
         if (n.startsWith("f_") || (n.length() <= 2 && n.matches("[a-z]+"))) {
            hasObf = true;
            break;
         }
      }

      if (!hasObf && !"layoutScale".equals(label)) {
         return label + " 的候选名里缺少混淆名 —— 生产环境读不到字段";
      }

      return null;
   }
}
