package top.kzre.fxpopupmanager;

import javafx.scene.Node;

import java.util.Optional;

/**
 * 浮层句柄：一次 show 对应一个实例，关闭后永久作废，不可复用。
 *
 * <p><b>本接口不提供 close</b> —— 关闭权只在 {@link PopupManager}。
 */
public interface PopupHandle {

    /** 是否已逻辑关闭。退出动画期间即为 true。 */
    boolean isClosed();

    /** 关联的浮层载体。 */
    PopupComponent getPopup();

    /** 显示序号，全局单调递增，同层内稳定排序用。 */
    long getSeq();

    /** 所属层级。 */
    PopupLayer getLayer();

    /** 定位锚点，无则 empty。 */
    Optional<Node> getAnchorNode();

    /** 父层点击策略。 */
    ParentClickAction getParentClickAction();

    /** 外部点击策略。 */
    OutsideClickAction getOutsideClickAction();

    /** 关闭策略。 */
    DismissPolicy getDismissPolicy();

    /** 关闭拦截器。 */
    OnDismiss getOnDismiss();

    /**
     * 逻辑关闭回调：{@code closed} 置位同一时刻<b>同步</b>触发，不等退出动画。
     * 用于无 UI 依赖的释放（解绑监听、注销 tracker）。触发时窗口<b>可能仍在显示</b>。
     */
    void addOnCloseHook(Runnable onClose);

    /**
     * 物理退出回调：窗口已 hide、退出动画已结束后触发。
     * 用于依赖 UI 已消失的资源释放。顺序保证 close → exit。
     */
    void addOnExitHook(Runnable onExit);
}