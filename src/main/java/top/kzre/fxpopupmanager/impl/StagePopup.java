package top.kzre.fxpopupmanager.impl;

import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import top.kzre.fxpopupmanager.PopupComponent;
import top.kzre.fxpopupmanager.PopupManager;
import top.kzre.fxpopupmanager.RootAttachment;

import java.util.Objects;
import java.util.Optional;

/**
 * 独立窗口形态：{@link Stage}。
 *
 * <p>寄宿窗口 = 自身。owner 与 anchor 与本形态无关 —— Stage 自带 owner，
 * 位置由自身 x/y 决定，因此不覆写 {@link #locate}，且 {@link #show} 不查询 manager。
 *
 * <p>交互根 = scene 的 root；Scene 被整体替换时监听自动迁移。
 */
public class StagePopup implements PopupComponent {

    private final Stage stage;
    private Scene attachedScene;

    public StagePopup(Stage stage) {
        this.stage = Objects.requireNonNull(stage, "stage");
    }

    @Override
    public void show(PopupManager manager) {
        if (!stage.isShowing()) stage.show();
    }

    @Override
    public void hide() {
        if (stage.isShowing()) stage.hide();
    }

    @Override
    public boolean isShowing() {
        return stage.isShowing();
    }

    /** Stage 有原生 toFront，一步到位、无副作用。 */
    @Override
    public void doToFront(PopupManager manager) {
        stage.toFront();
    }

    @Override
    public Runnable onHidden(EventHandler<WindowEvent> handler) {
        Objects.requireNonNull(handler, "handler");
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, handler);
        return () -> stage.removeEventHandler(WindowEvent.WINDOW_HIDDEN, handler);
    }

    @Override
    public Runnable onInteractionRoot(RootAttachment a) {
        Objects.requireNonNull(a, "attachment");
        javafx.beans.value.ChangeListener<Scene> sceneWatcher = (obs, oldScene, newScene) -> {
            detach(a);
            attach(a, newScene);
        };
        attach(a, stage.getScene());          // 契约：根已存在则立即同步 onAttach
        stage.sceneProperty().addListener(sceneWatcher);
        return () -> {
            stage.sceneProperty().removeListener(sceneWatcher);
            detach(a);
        };
    }

    private void attach(RootAttachment a, Scene s) {
        if (s == null) return;
        attachedScene = s;
        if (s.getRoot() != null) a.onAttach(s.getRoot());
    }

    private void detach(RootAttachment a) {
        Scene s = attachedScene;
        if (s == null) return;
        attachedScene = null;
        if (s.getRoot() != null) a.onDetach(s.getRoot());
    }

    @Override
    public Optional<Window> hostWindow() {
        return Optional.of(stage);
    }

    public Stage getStage() {
        return stage;
    }

    @Override
    public String toString() {
        return "StagePopup{stage=" + stage + '}';
    }
}