package top.kzre.fxpopupmanager;

import javafx.stage.Window;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 浮层栈。<b>只增不删的序列</b> + 各 handle 的 closed 标志共同构成唯一事实来源。
 * 关闭只翻标志；{@link #remove} 仅在需要提前出栈时按引用精确摘除。
 */
public final class LayerStack {

    private final List<DefaultPopupHandle> stack = new ArrayList<>();

    // ---------------- 写入 ----------------

    public void push(DefaultPopupHandle h) {
        stack.add(h);
    }

    /** 按<b>引用</b>摘除首个匹配项。不用 List.remove(Object)：同窗口多 handle 时会删错节点。 */
    public void remove(DefaultPopupHandle h) {
        for (int i = 0, n = stack.size(); i < n; i++) {
            if (stack.get(i) == h) {
                stack.remove(i);
                return;
            }
        }
    }

    public void clear() {
        stack.clear();
    }

    // ---------------- 查询 ----------------

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public boolean containsWindow(Window window) {
        for (DefaultPopupHandle h : stack) {
            if (h.getPopup().hostWindow().orElse(null) == window) return true;
        }
        return false;
    }

    /** 栈顶存活浮层；无则 empty。 */
    public Optional<DefaultPopupHandle> peekAlive() {
        for (int i = stack.size() - 1; i >= 0; i--) {
            DefaultPopupHandle h = stack.get(i);
            if (!h.isClosed()) return Optional.of(h);
        }
        return Optional.empty();
    }

    /** 存活浮层快照，按 zOrder + seq 升序（z-order 结算用）。 */
    public List<DefaultPopupHandle> aliveWindowsByZIndex() {
        return stack.stream()
                .filter(h -> !h.isClosed())
                .sorted(Comparator
                        .comparingInt((DefaultPopupHandle h) -> h.getLayer().getZIndex())
                        .thenComparingLong(DefaultPopupHandle::getSeq))
                .toList();
    }

    /** 存活浮层快照，<b>栈顶 → 栈底</b>。倒序遍历 O(n)，不用 indexOf。 */
    public List<DefaultPopupHandle> aliveTopDown() {
        List<DefaultPopupHandle> out = new ArrayList<>(stack.size());
        for (int i = stack.size() - 1; i >= 0; i--) {
            DefaultPopupHandle h = stack.get(i);
            if (!h.isClosed()) out.add(h);
        }
        return out;
    }

    /** 存活浮层快照，栈底 → 栈顶（顺序即"从早到晚"）。 */
    public List<DefaultPopupHandle> snapshotAlive() {
        return stack.stream().filter(h -> !h.isClosed()).toList();
    }
}