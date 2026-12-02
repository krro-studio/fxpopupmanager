package top.kzre.fxpopupmanager;

import javafx.stage.Window;

import java.util.Optional;

/**
 * 浮层管理器。一个实例对应一个 owner 窗口树。
 */
public interface PopupManager {



    /** 显示一个浮层。父层通过 {@code request.parentHandle(...)} 声明。 */
    PopupHandle show(PopupShowRequest request);

    /**
     * 关闭：自身 + 整棵子树。
     *
     * @param force true 时同时绕过 {@link DismissPolicy#NONE} 与 {@link OnDismiss}
     */
    void close(PopupHandle handle, boolean force);

    /** 关闭当前最上层浮层（含子树）。无存活浮层时无操作。 */
    void closeTop();

    /** 关闭所有可被外部事件关闭的浮层。 */
    void closeAll(boolean force);

    /** 释放管理器：关闭全部浮层、摘除全部监听器。可跨线程调用，内部切 FX 线程并同步等待。 */
    void dispose();

    /** 是否已释放。 */
    boolean isDisposed();

    /** 拥有者窗口；已被 GC 回收时返回 empty。 */
    Optional<Window> getOwner();

    /** 当前最上层存活浮层的窗口；无存活浮层则 empty。 */
    Optional<Window> getTopWindow();

    /**
     * 获取最上层的handle
     */
    Optional<PopupHandle> getTopHandle();

    boolean isValid();
}