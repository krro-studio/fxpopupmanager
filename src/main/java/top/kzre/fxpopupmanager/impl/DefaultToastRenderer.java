package top.kzre.fxpopupmanager.impl;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Material / Vuetify 风格的默认渲染器：胶囊底 + 标题 + 正文 + 动作 + 关闭。
 *
 * <p><b>零状态判断</b>：没有 isClosed 检查、没有 disable、没有事件过滤器。
 * 按钮就是一行转发 —— 连点会跑几次回调、什么时候该失效，
 * 全由 {@code ToastArea} 用状态位决定，与本类无关。
 *
 * <p><b>这里不 import ToastDismissReason</b>：关闭原因由调度层按实际路径记录
 * （点关闭按钮 = DISMISSED，动作按钮 = ACTION），渲染器无权指定。
 */
final class DefaultToastRenderer implements ToastRenderer {

    @Override
    public Node render(ToastSpec spec, ToastContext ctx) {
        VBox textCol = new VBox(2);
        textCol.setAlignment(Pos.CENTER_LEFT);

        if (spec.getTitle() != null) {
            Label t = new Label(spec.getTitle());
            t.setStyle("-fx-font-weight: bold; -fx-text-fill: white;");
            textCol.getChildren().add(t);
        }

        Label body = new Label(spec.getMessage());
        body.setWrapText(true);
        body.setMaxWidth(360);
        body.setStyle("-fx-text-fill: white; -fx-opacity: 0.92;");
        textCol.getChildren().add(body);

        HBox row = new HBox(16, textCol);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 16, 12, 16));
        row.setMaxWidth(440);
        row.setStyle("-fx-background-color: " + accent(spec.getSeverity())
                + "; -fx-background-radius: 8;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 12, 0, 0, 3);");

        if (spec.hasAction()) {
            Button action = new Button(spec.getActionLabel());
            action.setStyle("-fx-background-color: transparent; -fx-text-fill: white;"
                    + " -fx-underline: true; -fx-cursor: hand;");
            action.setOnAction(e -> ctx.fireAction());     // ← 幂等，调度层保证只跑一次
            row.getChildren().add(action);
        }

        if (spec.isDismissible()) {
            Button close = new Button("✕");
            close.setStyle("-fx-background-color: transparent; -fx-text-fill: white;"
                    + " -fx-cursor: hand;");
            close.setOnAction(e -> ctx.dismiss());         // ← 无参，不传原因
            row.getChildren().add(close);
        }

        row.setOnMouseEntered(e -> ctx.pauseTimer());
        row.setOnMouseExited(e -> ctx.resumeTimer());

        return row;
    }

    private static String accent(ToastSpec.Severity s) {
        return switch (s) {
            case SUCCESS -> "#2e7d32";
            case WARNING -> "#ef6c00";
            case ERROR   -> "#c62828";
            default      -> "#37474f";
        };
    }
}