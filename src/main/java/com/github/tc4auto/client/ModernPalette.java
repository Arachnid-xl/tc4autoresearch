package com.github.tc4auto.client;

/**
 * 统一色板。所有 UI 颜色集中在这里，方便整体换肤。
 * <p>颜色一律用 ARGB int（0xAARRGGBB），负数即带 alpha 的深色。</p>
 */
public final class ModernPalette {
   // ===== 背景 / 面板 =====
   public static final int BG_DEEPEST = -15789031;
   public static final int BG_PANEL = -401401566;
   public static final int BG_PANEL_EDGE = -2137292832;
   public static final int BG_CARD = -1340464848;
   public static final int BG_CARD_EDGE = 1299874962;
   public static final int BG_DIVIDER = 872415231;

   // ===== 按钮 =====
   public static final int BTN_DEFAULT = -870373581;
   public static final int BTN_HOVER = -13951155;
   public static final int BTN_TEXT = -1646107;
   public static final int BTN_TEXT_HOVER = -6501;
   public static final int BTN_TEXT_SUBTLE = -1330594107;
   public static final int BTN_EDGE = 1299874962;
   public static final int BTN_EDGE_HOVER = -1497852688;

   // ===== 强调色 =====
   public static final int ACCENT_VIOLET = -6586400;
   public static final int ACCENT_GOLD = -736406;
   public static final int ACCENT_BLUE = -10835482;
   public static final int ACCENT_ORANGE = -1007536;

   // ===== 文本 =====
   public static final int BTN_TEXT_TINTED = -856833;
   public static final int TITLE_MAIN = -6206;
   public static final int TITLE_SUB = -1062158651;
   public static final int HINT_FOOTER = -1334147950;

   // ===== 前置一览专用（1.0.7）=====

   /** 四类前置的类型色：研究 / 物品 / 扫描 / 要素。 */
   public static final int TYPE_RESEARCH = 0xFFFFD24A;
   public static final int TYPE_ITEM = 0xFF7FB5FF;
   public static final int TYPE_SCAN = 0xFF7FFF8F;
   public static final int TYPE_ASPECT = 0xFFFFAA7F;

   /** 行背景（普通 / 悬停）。 */
   public static final int ROW_BG = 0x5C101418;
   public static final int ROW_BG_HOVER = 0x8C1E2530;

   /** 行左侧类型徽章的底色（半透明）。 */
   public static final int BADGE_BG = 0x38000000;

   /** 行主标题文字色（非研究行）。 */
   public static final int ROW_TITLE = 0xFFE8EDF2;
   /** 行副标题（hint）文字色。 */
   public static final int ROW_HINT = 0xFF98A4B0;
   /** 行副标题悬停色。 */
   public static final int ROW_HINT_HOVER = 0xFFD0D8E0;

   /** 计数徽章（标题旁的「缺 N 项」小胶囊）底色。 */
   public static final int COUNT_BADGE_BG = 0x40FFD24A;
   /** 计数徽章文字色。 */
   public static final int COUNT_BADGE_TEXT = 0xFFFFE9A8;

   /** 滚动条轨道 / 滑块。 */
   public static final int SCROLLBAR_TRACK = 0x30FFFFFF;
   public static final int SCROLLBAR_THUMB = 0xB0FFD24A;

   /** 顶部渐变条（紫色 → 透明）。 */
   public static final int HEADER_GRADIENT = ACCENT_VIOLET;

   private ModernPalette() {
   }
}
