package top.kzre.fxpopupmanager.impl;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.PopupControl;
import javafx.scene.control.Skin;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import top.kzre.fxpopupmanager.PopupComponent;
import top.kzre.fxpopupmanager.PopupManager;
import top.kzre.fxpopupmanager.RootAttachment;

import java.util.Objects;
import java.util.Optional;

/**
 * {@link PopupControl} 形态（ContextMenu / Tooltip / 自定义）。
 *
 * <p>寄宿窗口 = owner 窗口。owner 不缓存，anchor / 坐标仅 show→hide 之间有效。
 * 置前机制同 {@link Popup}：hide + 重新 show 重排，属本类私有知识。
 *
 * <p>交互根 = skin 的 node；Skin 被整体替换时监听自动迁移。
 */
public class PopupControlPopup implements PopupComponent {

    private final PopupControl popupControl;

    private Node anchor;
    private double anchorX, anchorY;
    private Skin<?> attachedSkin;

    public PopupControlPopup(PopupControl popupControl) {
        this.popupControl = Objects.requireNonNull(popupControl, "popupControl");
        popupControl.setAutoHide(false);
    }

    @Override
    public void locate(Node anchor, double anchorX, double anchorY) {
        this.anchor = anchor;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
    }

    @Override
    public void show(PopupManager manager) {
        Objects.requireNonNull(manager, "manager");
        if (popupControl.isShowing()) return;
        Window owner = manager.getOwner().orElse(null);
        if (owner == null) {
            throw new IllegalStateException("owner window is not alive");
        }
        if (anchor != null) {
            popupControl.show(anchor, anchorX, anchorY);
        } else {
            popupControl.show(owner, anchorX, anchorY);
        }
    }

    @Override
    public void hide() {
        if (popupControl.isShowing()) popupControl.hide();
        anchor = null;
    }

    @Override
    public boolean isShowing() {
        return popupControl.isShowing();
    }

    @Override
    public void doToFront(PopupManager manager) {
        Window owner = manager.getOwner().orElse(null);
        if (owner == null) return;
        Node a = anchor;
        double x = anchorX, y = anchorY;
        popupControl.hide();
        if (a != null) popupControl.show(a, x, y);
        else popupControl.show(owner, x, y);
    }

    @Override
    public Runnable onHidden(EventHandler<WindowEvent> handler) {
        Objects.requireNonNull(handler, "handler");
        popupControl.addEventHandler(WindowEvent.WINDOW_HIDDEN, handler);
        return () -> popupControl.removeEventHandler(WindowEvent.WINDOW_HIDDEN, handler);
    }

    @Override
    public Runnable onInteractionRoot(RootAttachment a) {
        Objects.requireNonNull(a, "attachment");
        javafx.beans.value.ChangeListener<Skin<?>> skinWatcher = (obs, oldSkin, newSkin) -> {
            detach(a);
            attach(a, newSkin);
        };
        attach(a, popupControl.getSkin());     // 契约：根已存在则立即同步 onAttach
        popupControl.skinProperty().addListener(skinWatcher);
        return () -> {
            popupControl.skinProperty().removeListener(skinWatcher);
            detach(a);
        };
    }

    private void attach(RootAttachment a, Skin<?> s) {
        if (s == null || s.getNode() == null) return;
        attachedSkin = s;
        a.onAttach(s.getNode());
    }

    private void detach(RootAttachment a) {
        Skin<?> s = attachedSkin;
        if (s == null) return;
        attachedSkin = null;
        if (s.getNode() != null) a.onDetach(s.getNode());
    }

    @Override
    public Optional<Window> hostWindow() {
        return Optional.ofNullable(popupControl.getOwnerWindow());
    }

    public PopupControl getPopupControl() {
        return popupControl;
    }

    @Override
    public String toString() {
        return "PopupControlPopup{popupControl=" + popupControl + '}';
    }
}