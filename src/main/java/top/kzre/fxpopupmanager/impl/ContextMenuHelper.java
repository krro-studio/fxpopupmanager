package top.kzre.fxpopupmanager.impl;

import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import top.kzre.fxpopupmanager.*;

import java.util.Objects;
import java.util.Optional;

/**
 * 右键菜单 / 下拉菜单场景助手，<b>含级联子菜单</b>。
 * <b>无状态工具类</b>：全部静态，不持有 {@link PopupManager}。
 *
 * <p><b>形态</b>：{@link ContextMenu}（{@code PopupControl} 子类，由
 * {@link PopupControlPopup} 统一承载）。自带 MenuItem 体系、级联、CSS 与键盘导航。
 *
 * <p><b>语义</b>：点浮层外部只收栈顶这一支（{@link OutsideClickAction#CLOSE_TOP}）；
 * 点父菜单内容收掉它的子层（{@link ParentClickAction#CLOSE_DESCENDANTS}）。
 * 由管理器的 owner Scene 点击判定驱动，本类不装任何监听器。
 *
 * <p><b>坐标与尺寸全部由调用方给定，本类零推断</b>。
 * {@code Node} 没有宽高（{@code getWidth/getHeight} 只属于 {@code Region}），
 * 所以本类<b>不</b>读 anchor 尺寸、<b>不</b>提供"贴正下方"之类的默认值、
 * <b>不</b>探测菜单尺寸。翻边只在调用方同时给出菜单宽高且 anchor 有布局尺寸时生效；
 * 任一项未知就不翻，按给定偏移弹出，越界由管理器的 Side 夹取兜底。
 *
 * <p><b>线程</b>：所有方法须在 FX Application Thread 调用。
 */
public final class ContextMenuHelper {

    /**
     * 翻边安全边距。
     */
    public static final double FLIP_MARGIN = 8;

    /**
     * 尺寸未知哨兵值：传入即跳过对应方向的翻边。
     */
    public static final double UNKNOWN = Region.USE_COMPUTED_SIZE;

    private ContextMenuHelper() {
    }

    // ==================== 根菜单 ====================

    /**
     * 在 anchor 的指定偏移处弹出，按给定菜单尺寸翻边。
     *
     * @param manager    目标管理器
     * @param anchor     触发节点，必须已挂载
     * @param menu       菜单对象
     * @param offsetX    相对 anchor 原点的 X 偏移（anchor 原点 = 其局部坐标 0,0）
     * @param offsetY    相对 anchor 原点的 Y 偏移；"贴正下方"请自行传 anchor 的高度
     * @param menuWidth  菜单宽度；{@link #UNKNOWN} 表示未知，跳过横向翻边
     * @param menuHeight 菜单高度；{@link #UNKNOWN} 表示未知，跳过纵向翻边
     */
    public static Optional<PopupHandle> showAt(
            PopupManager manager, Node anchor,
            ContextMenu menu,
            double offsetX, double offsetY,
            double menuWidth, double menuHeight) {
        Objects.requireNonNull(manager, "manager");
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(menu, "menu");
        if (manager.getOwner().isEmpty()) return Optional.empty();

        Point2D pos = resolve(anchor, offsetX, offsetY, menuWidth, menuHeight);
        return Optional.of(manager.show(baseRequest(menu)
                .layer(PopupLayer.PANEL)
                .anchor(anchor)
                .anchorX(pos.getY())
                .anchorY(pos.getY())
                .build()));
    }

    // ==================== 级联子菜单 ====================

    /**
     * 把子菜单作为<b>独立浮层</b>挂到父菜单项右侧。
     *
     * <p><b>通常不需要</b>：把 {@link Menu} 加进父菜单 items，JavaFX 自带级联弹出、
     * 键盘导航与高亮。仅当子菜单必须是独立浮层（独立层级 / 独立关闭语义）时才用。
     *
     * @param parentHandle 父菜单句柄，已关闭时返回 empty
     * @param item         父菜单中的触发项（定位基准）
     * @param subMenu      子菜单
     * @param offsetX      相对 item 原点的 X 偏移；"贴右缘"请自行传 item 的宽度
     * @param offsetY      相对 item 原点的 Y 偏移
     * @param subMenuWidth 子菜单宽度；{@link #UNKNOWN} 表示未知，跳过横向翻边
     */
    public static Optional<PopupHandle> showSubmenu(
            PopupManager manager, PopupHandle parentHandle,
            Node item, ContextMenu subMenu,
            double offsetX, double offsetY,
            double subMenuWidth) {
        Objects.requireNonNull(manager, "manager");
        Objects.requireNonNull(parentHandle, "parentHandle");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(subMenu, "subMenu");
        if (parentHandle.isClosed()) return Optional.empty();

        double x = offsetX;
        if (subMenuWidth != UNKNOWN) {
            double itemRight = item.getBoundsInLocal().getMaxX();
            double itemRightScreen = item.localToScreen(itemRight, 0).getX();
            if (itemRightScreen + subMenuWidth
                    > rightEdgeOf(manager) - FLIP_MARGIN) {
                x = offsetX - subMenuWidth;                 // 翻到左侧
            }
        }

        return Optional.of(manager.show(baseRequest(subMenu)
                .layer(PopupLayer.PANEL)
                .parentHandle(parentHandle)
                .anchor(item)
                .anchorX(x)
                .anchorY(offsetY)
                .build()));
    }

    // ==================== 关闭 ====================

    public static void close(PopupManager manager, PopupHandle handle) {
        Objects.requireNonNull(manager, "manager");
        if (handle == null) return;
        manager.close(handle, false);
    }

    public static void closeTop(PopupManager manager) {
        Objects.requireNonNull(manager, "manager");
        manager.closeTop();
    }

    public static void closeAll(PopupManager manager) {
        Objects.requireNonNull(manager, "manager");
        manager.closeAll(false);
    }

    // ==================== 菜单构造样板 ====================

    /**
     * 批量塞 MenuItem。
     */
    public static ContextMenu menuOf(MenuItem... items) {
        ContextMenu m = new ContextMenu();
        if (items != null && items.length > 0) m.getItems().addAll(items);
        return m;
    }

    /**
     * 级联：把子菜单条目挂到 Menu 上，由平台负责弹出（推荐）。
     */
    public static Menu cascade(String text, ContextMenu subMenu) {
        Objects.requireNonNull(subMenu, "subMenu");
        Menu m = new Menu(Objects.requireNonNull(text, "text"));
        m.getItems().addAll(subMenu.getItems());
        return m;
    }

    // ==================== 内部 ====================

    private static PopupShowRequest.Builder baseRequest(ContextMenu menu) {
        return PopupShowRequest.builder()
                .popup(new PopupControlPopup(menu))
                .outsideClickAction(OutsideClickAction.CLOSE_TOP)
                .parentClickAction(ParentClickAction.CLOSE_DESCENDANTS)
                .dismissPolicy(DismissPolicy.AUTO);
    }

    /**
     * 纯函数：只在尺寸与 anchor 布局尺寸都已知时才翻边。
     * 不读任何 anchor 的宽高属性 —— anchor 尺寸同样由调用方以 offset 体现。
     */
    private static Point2D resolve(Node anchor,
                                    double offsetX, double offsetY,
                                    double menuWidth, double menuHeight) {
        double x = offsetX;
        double y = offsetY;

        if (menuHeight != UNKNOWN) {
            double anchorH = anchor.getBoundsInLocal().getHeight();
            if (anchorH > 0) {
                double anchorBottom = anchor.localToScreen(0, anchorH).getY();
                double spaceBelow = ownerBottom(anchor) - anchorBottom;
                double spaceAbove = anchor.localToScreen(0, 0).getY() - ownerTop(anchor);
                if (spaceBelow < menuHeight + FLIP_MARGIN
                        && spaceAbove > menuHeight + FLIP_MARGIN) {
                    y = offsetY - anchorH - menuHeight;      // 翻到 anchor 上方
                }
            }
        }
        if (menuWidth != UNKNOWN) {
            double anchorW = anchor.getBoundsInLocal().getWidth();
            if (anchorW > 0) {
                double anchorRight = anchor.localToScreen(anchorW, 0).getX();
                if (anchorRight + menuWidth > ownerRight(anchor) - FLIP_MARGIN) {
                    x = offsetX - anchorW - menuWidth;       // 右对齐
                }
            }
        }
        return new Point2D(x, y);
    }

    // ====================  owner 窗口边界（经 anchor 的 Scene 拿，不碰 manager） ====================

    private static double ownerRight(Node anchor) {
        return anchor.localToScreen(0, 0).getX()
                + sceneWidth(anchor) - anchor.getBoundsInLocal().getMinX();
    }

    private static double ownerBottom(Node anchor) {
        return anchor.localToScreen(0, 0).getY()
                + sceneHeight(anchor) - anchor.getBoundsInLocal().getMinY();
    }

    private static double ownerTop(Node anchor) {
        return anchor.localToScreen(0, 0).getY() - anchor.getBoundsInLocal().getMinY();
    }

    private static double sceneWidth(Node anchor) {
        return anchor.getScene() != null ? anchor.getScene().getWidth() : 0;
    }

    private static double sceneHeight(Node anchor) {
        return anchor.getScene() != null ? anchor.getScene().getHeight() : 0;
    }

    /**
     * showSubmenu 用：owner 右缘屏幕坐标。
     */
    private static double rightEdgeOf(PopupManager manager) {
        return manager.getOwner().map(w -> w.getX() + w.getWidth()).orElse(Double.MAX_VALUE);
    }
}