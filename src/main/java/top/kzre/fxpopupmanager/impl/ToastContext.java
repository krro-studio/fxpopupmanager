package top.kzre.fxpopupmanager.impl;

/**
 * 渲染器可用的<b>用户视图</b>：只有能力，没有判定，也没有生命周期细节。
 *
 * <p>渲染器不需要知道动画、不需要防重入、不需要判断存活 ——
 * {@link #fireAction()} 由调度层保证回调至多执行一次。
 *
 * <p><b>注意这里没有 {@code dismiss(ToastDismissReason)}</b>：
 * 关闭原因是调度层的事实（点关闭按钮 = DISMISSED，动作按钮 = ACTION），
 * 不由渲染器决定。渲染器只能表达"用户想关"，不能声称"为什么关"。
 */
public interface ToastContext {

    ToastSpec getSpec();

    /** 请求关闭（用户点了关闭按钮）。幂等。 */
    void dismiss();

    boolean isClosed();

    /**
     * 请求触发该条的动作，<b>整个生命周期内回调至多执行一次</b>。
     *
     * @return true 表示本次调用真正执行了回调
     */
    boolean fireAction();

    void resetTimeout();

    void pauseTimer();

    void resumeTimer();
}