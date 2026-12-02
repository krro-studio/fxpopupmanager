package top.kzre.fxpopupmanager.impl;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import top.kzre.fxpopupmanager.PopupComponent;
import top.kzre.fxpopupmanager.PopupManager;
import top.kzre.fxpopupmanager.RootAttachment;

import java.util.Objects;
import java.util.Optional;

/**
 * 场景图节点形态 —— 生命周期<b>不托管</b>：
 * {@link #show} / {@link #hide} 为 no-op（挂载与移除由调用方完成），
 * {@link #onHidden} 返回的句柄不会触发任何回调。
 *
 * <p><b>寄宿窗口</b> = 该 Node 当前挂载所在场景的窗口。这是真实窗口，
 * 所以管理器对它做焦点恢复、toFront 都与窗口形态走同一条代码路径，
 * 不因"没有独立窗口"而能力打折。未挂载时返回 empty。
 *
 * <p>anchor 即自身 —— 节点形态的定位语义就是"我挂在这里"。
 */
public class NodePopup implements PopupComponent {

    private final Node node;

    public NodePopup(Node node) {
        this.node = Objects.requireNonNull(node, "node");
    }

    @Override
    public void show(PopupManager manager) {
        // no-op：调用方自行加入场景图
    }

    @Override
    public void hide() {
        // no-op：调用方自行移除
    }

    @Override
    public boolean isShowing() {
        return node.getScene() != null;
    }

    @Override
    public void doToFront(PopupManager manager) {
        node.toFront();
    }

    @Override
    public Runnable onHidden(EventHandler<WindowEvent> handler) {
        // 生命周期不托管，永不触发；仍返回可安全调用的反注册句柄
        return () -> { };
    }

    @Override
    public Runnable onInteractionRoot(RootAttachment a) {
        Objects.requireNonNull(a, "attachment");
        a.onAttach(node);
        return () -> a.onDetach(node);
    }

    @Override
    public Optional<Window> hostWindow() {
        Scene s = node.getScene();
        return (s == null) ? Optional.empty() : Optional.ofNullable(s.getWindow());
    }

    public Node getNode() {
        return node;
    }

    @Override
    public String toString() {
        return "NodePopup{node=" + node + '}';
    }
}