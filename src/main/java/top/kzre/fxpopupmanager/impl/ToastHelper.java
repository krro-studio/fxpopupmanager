package top.kzre.fxpopupmanager.impl;

import javafx.animation.FadeTransition;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.stage.Window;
import javafx.util.Duration;
import top.kzre.fxpopupmanager.*;

import java.util.Objects;
import java.util.Optional;

/**
 * Toast / 轻提示场景助手。<b>无状态工具类</b>：全部静态，不持有
 * {@link PopupManager} —— 管理器是每次调用的输入，不是本类的身份。
 *
 * <p><b>语义</b>：被动 informational，不参与父子链、不抢焦点。点界面任意处立即消失，
 * 且一次收掉所有 Toast（{@link OutsideClickAction#CLOSE_ALL}）。无
 * {@code ParentClickAction} —— Toast 没有子层。
 *
 * <p><b>定位</b>：<b>无 anchor</b>，位置全由 {@link PositionInsets} 决定
 * （{@link javafx.geometry.Pos} 九宫格 + 两条边的内缩）。尺寸分两步拿：
 * 先用 {@code prefWidth/prefHeight} 给一个初值，显示后再用真实
 * {@code bounds} 回修一次，保证精确贴边。
 *
 * <p><b>线程</b>：所有方法须在 FX Application Thread 调用。
 */
public final class ToastHelper {

    /** 默认贴右下角，间距 24 / 48。 */
    public static final PositionInsets DEFAULT_INSETS =
            new PositionInsets(javafx.geometry.Pos.BOTTOM_RIGHT, 24, 48);

    /** 默认淡入淡出时长。 */
    public static final double DEFAULT_FADE_MILLIS = 180;

    private ToastHelper() {
    }

    // ==================== 显示 ====================

    /** 默认位置（右下）、默认动画的 Toast。 */
    public static Optional<PopupHandle> show(PopupManager manager, Node content) {
        return show(manager, content, null, DEFAULT_INSETS, DEFAULT_FADE_MILLIS);
    }

    /** 指定位置，默认动画。 */
    public static Optional<PopupHandle> show(PopupManager manager, Node content,
                                             PositionInsets insets) {
        return show(manager, content, null, insets, DEFAULT_FADE_MILLIS);
    }

    /** 指定关闭回调与位置。 */
    public static Optional<PopupHandle> show(PopupManager manager, Node content,
                                             OnDismiss onDismiss,
                                             PositionInsets insets) {
        return show(manager, content, onDismiss, insets, DEFAULT_FADE_MILLIS);
    }

    /**
     * 完全指定参数的 Toast。
     *
     * @param manager    目标管理器，恒非 null
     * @param content    内容节点，将加入内部 Popup 的 content，同时作为动画目标
     * @param onDismiss  关闭回调，可为 null；在 FX Application Thread 触发
     * @param insets     贴附位置与内缩，恒非 null
     * @param fadeMillis 淡入淡出时长；&lt;= 0 表示不加动画
     */
    public static Optional<PopupHandle> show(PopupManager manager, Node content,
                                             OnDismiss onDismiss,
                                             PositionInsets insets,
                                             double fadeMillis) {
        Objects.requireNonNull(manager, "manager");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(insets, "insets");

        Window owner = manager.getOwner().orElse(null);
        if (owner == null) return Optional.empty();

        // 具体类型留在本地：平台操作（setOnShown / setX / setY）走它。
        // 内容节点就是参数 content —— 不从组件反查，组件契约上没有"内容"概念。
        javafx.stage.Popup platformPopup = new javafx.stage.Popup();
        platformPopup.getContent().add(content);
        Popup component = new Popup(platformPopup);

        // 初值用 pref 尺寸；显示后再按真实 bounds 回修
        Point2D origin = insets.locate(owner,
                content.prefWidth(-1), content.prefHeight(-1));

        PopupShowRequest.Builder req = PopupShowRequest.builder()
                .popup(component)
                .layer(PopupLayer.TOAST)
                .anchor(null)                     // 无 anchor：屏幕坐标定位
                .anchorX(origin.getX())
                .anchorY(origin.getY())
                .outsideClickAction(OutsideClickAction.CLOSE_ALL)
                .dismissPolicy(DismissPolicy.AUTO);

        if (onDismiss != null) req.onDismiss(onDismiss);
        if (fadeMillis > 0) {
            req.enterAnimation(fadeIn(content, fadeMillis));
            req.exitAnimation(fadeOut(content, fadeMillis));
        }

        PopupHandle handle = manager.show(req.build());

        // 此刻内容可能尚未布局；显示后按真实尺寸回修，真正贴住指定位置
        platformPopup.setOnShown(e -> {
            platformPopup.setOnShown(null);
            reflow(platformPopup, owner, insets, content);
        });
        return Optional.of(handle);
    }

    /** 内容尺寸已知后重算屏幕坐标。尺寸仍不可用时保持初值，不越界。 */
    private static void reflow(javafx.stage.Popup popup, Window owner,
                               PositionInsets insets, Node content) {
        double w = content.getBoundsInLocal().getWidth();
        double h = content.getBoundsInLocal().getHeight();
        if (w <= 0 || h <= 0) return;
        Point2D p = insets.locate(owner, w, h);
        popup.setX(p.getX());
        popup.setY(p.getY());
    }

    // ==================== 关闭 ====================

    /**
     * 关闭当前存活的所有 Toast。
     *
     * <p>用 closeAll 而非 closeTop —— 后者只关栈顶一条，与名字不符。
     * 注意：调用方若混用了其它浮层，它们同样会被关掉。
     */
    public static void dismissAll(PopupManager manager) {
        Objects.requireNonNull(manager, "manager");
        manager.closeAll(false);
    }

    // ==================== 动画 ====================

    /** 淡入策略。动画目标就是调用方传入的 content，不从组件反查。 */
    private static AnimationStrategy fadeIn(Node target, double millis) {
        Objects.requireNonNull(target, "target");
        return handle -> {
            target.setOpacity(0.0);
            FadeTransition ft = new FadeTransition(Duration.millis(millis), target);
            ft.setFromValue(0.0);
            ft.setToValue(1.0);
            return ft;
        };
    }

    /** 淡出策略。与淡入对称，不共用带开关参数的单一方法。 */
    private static AnimationStrategy fadeOut(Node target, double millis) {
        Objects.requireNonNull(target, "target");
        return handle -> {
            target.setOpacity(1.0);
            FadeTransition ft = new FadeTransition(Duration.millis(millis), target);
            ft.setFromValue(1.0);
            ft.setToValue(0.0);
            return ft;
        };
    }
}