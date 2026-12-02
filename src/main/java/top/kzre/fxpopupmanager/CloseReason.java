package top.kzre.fxpopupmanager;

/**
 * 关闭原因。{@link OnDismiss} 可据此区分"用户主动关"与"系统级联关"。
 */
public enum CloseReason {

    /** 用户显式调用 {@code manager.close(...)}。 */
    EXPLICIT,

    /** 用户点击了浮层之外的区域。 */
    OUTSIDE_CLICK,

    /** 按下 Esc。 */
    ESC,

    /** 本 manager 名下窗口树整体失焦。 */
    FOCUS_LOST,

    /** 父浮层关闭导致的级联关闭。 */
    PARENT_CLOSED,

    /** 浮层自身窗口被隐藏（点 X / Alt+F4 / 代码 hide）。 */
    WINDOW_HIDDEN,

    /** 管理器 dispose 引发的强制清理。 */
    MANAGER_DISPOSED
}