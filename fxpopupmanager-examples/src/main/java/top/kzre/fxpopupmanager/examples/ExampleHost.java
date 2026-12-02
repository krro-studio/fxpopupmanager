package top.kzre.fxpopupmanager.examples;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import top.kzre.fxpopupmanager.DefaultPopupManager;
import top.kzre.fxpopupmanager.PopupManager;

/**
 * 示例共用装配：一个 owner 窗口 + 一个绑定到它的 {@link PopupManager}。
 *
 * <p>所有浮层操作都必须在 FX Application Thread 上；{@code Application.launch()}
 * 保证 {@code start()} 跑在该线程，因此示例不在别处做线程切换。
 */
final class ExampleHost {

    private final Stage owner;
    private final PopupManager manager;
    private final VBox toolbar;

    ExampleHost(Stage stage, String title) {
        this.owner = stage;
        this.manager = DefaultPopupManager.builder().owner(stage).build();

        Button closeAll = new Button("关闭全部浮层");
        closeAll.setOnAction(e -> manager.closeAll(false));

        Button topMost = new Button("关闭最上层");
        topMost.setOnAction(e -> manager.closeTop());

        toolbar = new VBox(6,
                new Label("工具栏 —— 点这里也算\"点浮层外部\""),
                new HBox(8, closeAll, topMost));
        toolbar.setPadding(new Insets(10));

        BorderPane root = new BorderPane();
        root.setTop(toolbar);
        root.setCenter(new StackPane(new Label("内容区")));

        stage.setScene(new Scene(root, 720, 480));
        stage.setTitle(title);
    }

    Stage owner() { return owner; }
    PopupManager manager() { return manager; }

    /** 在工具栏放一个演示按钮。 */
    void addAction(String text, Runnable action) {
        Button b = new Button(text);
        b.setOnAction(e -> action.run());
        toolbar.getChildren().add(b);
    }

    void show() {
        owner.show();
    }

    /** 窗口关闭时释放管理器 —— 摘监听器，避免泄漏。 */
    void onClose(Runnable hook) {
        owner.setOnHidden(e -> {
            hook.run();
            manager.dispose();
        });
    }
}