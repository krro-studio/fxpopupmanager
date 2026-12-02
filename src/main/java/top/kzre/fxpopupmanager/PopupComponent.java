package top.kzre.fxpopupmanager;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.util.Optional;

/**
 * 浮层载体。形态差异收在实现类里，管理器与事件安装代码不出现任何形态判断。
 *
 * <p><b>职责</b>：组件自己决定怎么显示、怎么置前、怎么隐藏；需要全局事实时
 * 向传入的 {@link PopupManager} 查询（owner / 栈顶句柄）。
 *
 * <p><b>生命周期</b>：实现是独立实体，与"显示到哪个 owner、被谁托管"无关。
 * 不缓存 owner；anchor / 坐标仅在 show→hide 之间有效。
 *
 * <p>只依赖 JDK / JavaFX / 本包公开类型，第三方可在包外完整实现。
 */
public interface PopupComponent {

    /**
     * 显示。幂等（已显示时忽略本次定位参数）。
     *
     * @param manager 上下文来源，恒非 null
     */
    void show(PopupManager manager);

    /** 隐藏。幂等。隐藏后不得再持有 owner / anchor。 */
    void hide();

    /** 是否正在显示。 */
    boolean isShowing();

    /**
     * 把<b>当前正在显示</b>的浮层置于其可及范围最前。
     *
     * <p>已处于最前时必须 no-op（防闪屏）。默认实现拿栈顶句柄的
     * {@link PopupHandle#getPopup()} 与自身比较来判断 —— 层级序列只有管理器
     * 持有，组件不维护任何顺序状态，也不需要传自身句柄。
     *
     * <p>无原生置前能力的形态覆写 {@link #doToFront} 写自己的机制：
     * "怎么做"是组件私事，不外泄给管理器。
     */
    default void toFront(PopupManager manager) {
        if (!isShowing()) return;
        boolean topmost = manager.getTopHandle()
                .map(PopupHandle::getPopup)
                .map(p -> p == this)
                .orElse(false);
        if (topmost) return;                 // 已是栈顶：不动，避免闪屏
        doToFront(manager);
    }

    /** 真正执行置前的形态专属动作，由 {@link #toFront} 确认需要后置后才调用。 */
    void doToFront(PopupManager manager);

    /**
     * 接收本次显示的定位信息。仅需要定位的形态（{@code Popup} / {@code PopupControl}）
     * 覆写，其余形态忽略 —— 这是实现按需取用调用期参数，不是契约缺陷。
     */
    default void locate(Node anchor, double anchorX, double anchorY) { }

    /** 注册"已隐藏"通知，返回反注册句柄。任何途径导致的消失都必须触发。 */
    Runnable onHidden(EventHandler<WindowEvent> handler);

    /**
     * 注册交互根节点的挂载/变更通知。契约：
     * 调用时根已存在则立即同步 onAttach；根被替换先 detach 旧再 attach 新；
     * 返回的 Runnable 执行后不再回调，且对当前根一定调过 onDetach。
     * 所有回调在 FX Application Thread。
     */
    Runnable onInteractionRoot(RootAttachment attachment);

    /**
     * 本浮层内容<b>寄宿</b>的窗口 —— 内容最终被渲染到的那个窗口。
     *
     * <ul>
     *   <li>{@code Stage} 形态：Stage 自身；</li>
     *   <li>{@code Popup} / {@code PopupControl} 形态：其 owner 窗口；</li>
     *   <li>{@code Node} 形态：该 Node 当前挂载所在场景的窗口。</li>
     * </ul>
     *
     * <p>因此可用于恢复焦点：Node 形态返回的宿主窗口同样是真实窗口，
     * {@code requestFocus()} 对它有效。未挂载 / 未显示时返回 empty。
     */
    Optional<Window> hostWindow();

}