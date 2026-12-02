package top.kzre.fxpopupmanager.impl;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Modality;
import javafx.stage.Stage;
import top.kzre.fxpopupmanager.*;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 模态窗口场景助手。<b>无状态工具类</b>：全部静态，不持有 {@link PopupManager}。
 *
 * <p><b>核心约定</b>：模态的<b>阻塞由 JavaFX 自身保证</b> ——
 * {@link Modality#WINDOW_MODAL} 会让 owner 及其祖先窗口不可交互。
 * 因此管理器侧<b>不得</b>再用"点击外部 / 失焦"去关它：那既多余又会与平台的
 * 模态行为打架（点了 owner 根本收不到事件，白装监听）。故本类固定使用
 * {@link OutsideClickAction#NONE}。
 *
 * <p><b>关闭语义</b>：{@link DismissPolicy#NONE} —— 只能由模态自己的按钮、
 * 或程序显式 close 关掉；{@code force} 可绕过（如应用退出）。
 *
 * <p><b>生命周期</b>：Stage 先 {@code show()} 再登记进管理器 —— 管理器的
 * {@code show} 会立刻查询 {@code hostWindow()} 并做焦点追踪，此时窗口必须已存在。
 * Stage 隐藏后的清理由管理器自己的 WINDOW_HIDDEN 监听完成
 * （{@link StagePopup#onHidden}），本类<b>不</b>再重复注册，避免双重关闭。
 *
 * <p><b>线程</b>：所有方法须在 FX Application Thread 调用。
 */
public final class ModalHelper {

    /** 默认尺寸。 */
    public static final double DEFAULT_WIDTH = 320;
    public static final double DEFAULT_HEIGHT = 160;

    private ModalHelper() {
    }

    // ==================== 显示 ====================

    /**
     * 显示一个 WINDOW_MODAL 模态窗口。
     *
     * @param manager 目标管理器
     * @param owner   宿主窗口，恒非 null（WINDOW_MODAL 必须有 owner，否则退化为 APPLICATION_MODAL）
     * @param title   标题
     * @param content 内容文本
     * @return 句柄；owner 为 null 或管理器不可用时返回 empty
     */
    public static Optional<PopupHandle> show(
            PopupManager manager, Stage owner,
            String title, String content) {
        Objects.requireNonNull(content, "content");
        return show(manager, owner, title, new javafx.scene.control.Label(content),
                DEFAULT_WIDTH, DEFAULT_HEIGHT, null);
    }

    /**
     * 显示一个自定义内容的模态窗口。
     *
     * @param manager    目标管理器
     * @param owner      宿主窗口
     * @param title      标题，可为 null
     * @param content    内容节点（可含自己的按钮）
     * @param width      场景宽
     * @param height     场景高
     * @param onDismiss  关闭回调，可为 null；在 FX Application Thread 触发
     */
    public static Optional<PopupHandle> show(PopupManager manager, Stage owner,
                                             String title, Node content,
                                             double width, double height,
                                             Consumer<CloseReason> onDismiss) {
        Objects.requireNonNull(manager, "manager");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(content, "content");
        if (manager.getOwner().isEmpty()) return Optional.empty();

        Stage modal = buildStage(owner, title, content, width, height);

        // 登记进管理器；显示由 StagePopup.show 自己完成 —— 不在 Helper 里提前 show
        PopupShowRequest.Builder req = PopupShowRequest.builder()
                .popup(new StagePopup(modal))
                .layer(PopupLayer.MODAL)
                .anchor(null)                              // Stage 自带 owner，位置由 x/y 决定
                .outsideClickAction(OutsideClickAction.NONE)   // 平台已阻塞，无需再管
                .parentClickAction(ParentClickAction.NONE)     // 模态无父子菜单语义
                .dismissPolicy(DismissPolicy.NONE);            // 只能显式关闭

        if (onDismiss != null) {
            req.onDismiss((h, reason) -> {
                onDismiss.accept(reason);
                return DismissDecision.allow();
            });
        }

        PopupHandle handle = manager.show(req.build());

        // 管理器已 disposed 时新句柄不存活，窗口也就没被 show，收掉它避免泄漏
        if (handle.isClosed()) modal.hide();
        return Optional.of(handle);
    }

    // ==================== 关闭 ====================

    /** 显式关闭模态（正常路径，走 OnDismiss 回调）。 */
    public static void close(PopupManager manager, PopupHandle handle) {
        Objects.requireNonNull(manager, "manager");
        if (handle == null) return;
        manager.close(handle, false);
    }

    /**
     * 强制关闭模态（绕过 DismissPolicy.NONE 与 OnDismiss）。
     * 用于应用退出等必须立即收场的场景。
     */
    public static void forceClose(PopupManager manager, PopupHandle handle) {
        Objects.requireNonNull(manager, "manager");
        if (handle == null) return;
        manager.close(handle, true);
    }

    /** 关闭栈顶模态。 */
    public static void closeTop(PopupManager manager) {
        Objects.requireNonNull(manager, "manager");
        manager.closeTop();
    }

    // ==================== 内部 ====================

    private static Stage buildStage(Stage owner, String title, Node content,
                                    double width, double height) {
        Stage modal = new Stage();
        modal.initOwner(owner);
        modal.initModality(Modality.WINDOW_MODAL);
        if (title != null) modal.setTitle(title);
        modal.setScene(new Scene(new StackPane(content), width, height));
        return modal;
    }

    /** 便捷：带"确定/取消"的标准模态内容。 */
    public static Node confirmContent(String message, Runnable onConfirm, Runnable onCancel) {
        javafx.scene.control.Label label = new javafx.scene.control.Label(message);
        label.setWrapText(true);

        Button ok = new Button("确定");
        ok.setDefaultButton(true);
        ok.setOnAction(e -> {
            if (onConfirm != null) onConfirm.run();
        });

        Button cancel = new Button("取消");
        cancel.setCancelButton(true);
        cancel.setOnAction(e -> {
            if (onCancel != null) onCancel.run();
        });

        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(8, ok, cancel);
        buttons.setStyle("-fx-alignment: center-right;");

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(12, label, buttons);
        root.setStyle("-fx-padding: 20;");
        return root;
    }
}