package top.kzre.fxpopupmanager.impl;

/**
 * {@code ToastArea.show} 的返回值 —— <b>调用方视图</b>。
 *
 * <p>{@link #isClosed()} 反映<b>逻辑</b>死亡：调用返回时已成立，不等动画。
 * 调用方只能请求关闭，不能指定原因 —— 原因由调度层按实际路径记录。
 */
public interface ToastHandle {

    ToastSpec getSpec();

    /** 关闭原因；尚未关闭时为 {@code null}。 */
    ToastDismissReason getReason();

    /** 逻辑上是否已关闭（立即可见，不等动画）。 */
    boolean isClosed();

    /** 请求关闭。幂等。须在 FX Application Thread 调用。 */
    void dismiss();
}