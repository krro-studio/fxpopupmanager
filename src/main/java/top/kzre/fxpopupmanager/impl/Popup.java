package top.kzre.fxpopupmanager.impl;

import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import top.kzre.fxpopupmanager.PopupComponent;
import top.kzre.fxpopupmanager.PopupManager;
import top.kzre.fxpopupmanager.RootAttachment;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@link Popup} 形态。
 *
 * <p>寄宿窗口 = Popup#getOwnerWindow()（宿主窗口），<b>不是</b> Popup 自身 ——
 * Popup 虽是 Window 子类，内容实际渲染在宿主之上，焦点恢复必须落在宿主。
 *
 * <p>owner 不缓存：每次 show 经 {@link PopupManager#getOwner()} 现取。anchor / 坐标
 * 经 {@link #locate} 传入，仅 show→hide 之间有效，hide 即清空。
 *
 * <p>交互根 = content 中的每个节点（Popup 无单一 root），content 被替换时自动迁移。
 *
 * <p><b>置前机制</b>：无原生 API，以 hide + 重新 show 借"后 show 者在前"排到最前，
 * 并自行屏蔽由此引发的 WINDOW_HIDDEN。这是本类私有知识，管理器不知情。
 */
public class Popup implements PopupComponent {

    private final javafx.stage.Popup popup;

    private Node anchor;
    private double anchorX, anchorY;

    /** 自身 hide / 重排引发的 hide，不当作"用户关窗"。 */
    private boolean selfDriven;

    public Popup(javafx.stage.Popup popup) {
        this.popup = Objects.requireNonNull(popup, "popup");
        popup.setAutoHide(false);
    }


    /** 平台对象。 */
    public javafx.stage.Popup getPopup() {
        return popup;
    }



    // ==================== PopupComponent ====================

    @Override
    public void locate(Node anchor, double anchorX, double anchorY) {
        this.anchor = anchor;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
    }

    @Override
    public void show(PopupManager manager) {
        Objects.requireNonNull(manager, "manager");
        if (popup.isShowing()) return;
        Window owner = manager.getOwner().orElse(null);
        if (owner == null) {
            throw new IllegalStateException("owner window is not alive");
        }
        selfDriven = true;
        try {
            showAttachedTo(owner);
        } finally {
            selfDriven = false;
        }
    }

    @Override
    public void hide() {
        if (!popup.isShowing()) return;
        selfDriven = true;
        try {
            popup.hide();
        } finally {
            selfDriven = false;
        }
        anchor = null;
    }

    @Override
    public boolean isShowing() {
        return popup.isShowing();
    }

    @Override
    public void doToFront(PopupManager manager) {
        Window owner = manager.getOwner().orElse(null);
        if (owner == null) return;
        Node a = anchor;
        double x = anchorX, y = anchorY;
        selfDriven = true;
        try {
            popup.hide();
            if (a != null) popup.show(a, x, y);
            else popup.show(owner, x, y);
        } finally {
            selfDriven = false;
        }
    }

    private void showAttachedTo(Window owner) {
        if (anchor != null) popup.show(anchor, anchorX, anchorY);
        else popup.show(owner, anchorX, anchorY);
    }

    @Override
    public Runnable onHidden(EventHandler<WindowEvent> handler) {
        Objects.requireNonNull(handler, "handler");
        EventHandler<WindowEvent> filtered = e -> {
            if (selfDriven) return;
            handler.handle(e);
        };
        popup.addEventHandler(WindowEvent.WINDOW_HIDDEN, filtered);
        return () -> popup.removeEventHandler(WindowEvent.WINDOW_HIDDEN, filtered);
    }

    @Override
    public Runnable onInteractionRoot(RootAttachment a) {
        Objects.requireNonNull(a, "attachment");
        List<Node> attached = new ArrayList<>(popup.getContent());
        for (Node n : attached) a.onAttach(n);

        ListChangeListener<Node> contentWatcher = c -> {
            while (c.next()) {
                if (c.wasRemoved()) {
                    for (Node n : c.getRemoved()) {
                        if (!popup.getContent().contains(n)) {
                            attached.remove(n);
                            a.onDetach(n);
                        }
                    }
                }
                if (c.wasAdded()) {
                    for (Node n : c.getAddedSubList()) {
                        if (!attached.contains(n)) {
                            attached.add(n);
                            a.onAttach(n);
                        }
                    }
                }
            }
        };
        popup.getContent().addListener(contentWatcher);
        return () -> {
            popup.getContent().removeListener(contentWatcher);
            for (Node n : attached) a.onDetach(n);
            attached.clear();
        };
    }

    @Override
    public Optional<Window> hostWindow() {
        return Optional.ofNullable(popup.getOwnerWindow());
    }

    @Override
    public String toString() {
        return "Popup{popup=" + popup + '}';
    }
}