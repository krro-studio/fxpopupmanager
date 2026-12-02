package top.kzre.fxpopupmanager.impl;

/**
 * 单条 Toast 的关闭原因。
 *
 * <p>逻辑关闭与视觉退场是两件事：本枚举描述<b>逻辑</b>关闭的原因，
 * 在 {@code closed} 置位的那一刻就确定，与动画无关。
 */
public enum ToastDismissReason {
    /** 计时到期。 */
    TIMEOUT,
    /** 用户点了动作按钮。 */
    ACTION,
    /** 用户点了关闭按钮。 */
    DISMISSED,
    /** 同 key 的新 Toast 顶掉了它。 */
    REPLACED,
    /** 超出容量被挤出。 */
    EVICTED,
    /** {@code ToastArea.dispose()}。 */
    SHUTDOWN
}