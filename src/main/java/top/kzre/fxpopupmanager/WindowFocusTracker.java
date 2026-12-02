package top.kzre.fxpopupmanager;

import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.stage.Window;
import top.kzre.fxpopupmanager.util.WeakReferenceSet;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 登记本 manager 名下所有浮层窗口，回答"我的窗口树里还有没有窗口处于聚焦"。
 *
 * <p>{@link #track} 挂 focusedProperty 监听（同窗口重复登记是 no-op），
 * {@link #untrack} / {@link #dispose} 负责摘除 —— 否则 Window 会被 listener 强引用住而泄漏。
 */
public class WindowFocusTracker {

    private final WeakReferenceSet<Window> windowRefs = new WeakReferenceSet<>();

    private final List<ChangeListener<Boolean>> focusLostListeners = new ArrayList<>();

    /**
     * 失焦广播器。声明在字段区，先于任何使用它的方法，
     * 避免"在自身定义内读取字段"的初始化顺序问题。
     * 只在 focused → unfocused 时广播。
     */
    private final ChangeListener<Boolean> focusListener =
            (obs, was, now) -> { if (!now) notifyFocusMaybeLost(obs, was, false); };

    /** 登记窗口并挂监听。重复登记同一窗口是 no-op。 */
    public void track(Window window) {
        if (window == null) return;
        if (windowRefs.contains(window)) return;
        window.focusedProperty().addListener(focusListener);
        windowRefs.add(window);
    }

    /** 注销窗口并摘监听。幂等。 */
    public void untrack(Window window) {
        if (window == null) return;
        window.focusedProperty().removeListener(focusListener);
        windowRefs.remove(window);
    }

    /**
     * 注册"任一已登记窗口失焦"监听。
     * 回调在 FX 线程触发；同一次失焦可能被多个窗口各触发一次。
     * 返回反注册句柄，<b>必须</b>在不再需要时调用。
     */
    public Runnable addFocusLostListener(ChangeListener<Boolean> l) {
        if (l == null) return () -> { };
        focusLostListeners.add(l);
        return () -> focusLostListeners.remove(l);
    }

    private void notifyFocusMaybeLost(ObservableValue<? extends Boolean> src, Boolean was, Boolean now) {
        for (ChangeListener<Boolean> l : new ArrayList<>(focusLostListeners)) {
            l.changed(src, was, now);
        }
    }

    /** 本 manager 窗口树中是否有任一窗口处于聚焦。查询时顺带清理死引用。 */
    public boolean anyFocus() {
        windowRefs.cleanup();
        Iterator<Window> it = windowRefs.iterator();
        while (it.hasNext()) {
            Window w = it.next();
            if (w != null && w.isShowing() && w.isFocused()) return true;
        }
        return false;
    }

    /** 摘除全部窗口上的 focusedProperty 监听并清空登记。 */
    public void dispose() {
        List<Window> alive = new ArrayList<>();
        Iterator<Window> it = windowRefs.iterator();
        while (it.hasNext()) {
            Window w = it.next();
            if (w != null) alive.add(w);
        }
        for (Window w : alive) w.focusedProperty().removeListener(focusListener);
        windowRefs.clear();
        focusLostListeners.clear();
    }
}