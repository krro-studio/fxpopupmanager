package top.kzre.fxpopupmanager.examples;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import top.kzre.fxpopupmanager.CloseReason;
import top.kzre.fxpopupmanager.DismissDecision;
import top.kzre.fxpopupmanager.impl.PositionInsets;
import top.kzre.fxpopupmanager.impl.ToastHelper;

/**
 * Toast 用法示例。
 *
 * <p>演示四件事：
 * <ol>
 *   <li>Toast 无 anchor —— 位置完全由 {@link PositionInsets} 决定，与鼠标、控件无关；</li>
 *   <li>四个角都能贴，{@code CornerInsets} 把"哪个角"和"离边多远"绑成一个值；</li>
 *   <li>{@link CloseReason} 是管理器给的原值，Helper 不另造枚举；</li>
 *   <li>连点会叠多条，{@code dismissAll} 一次收干净 —— 靠的是 CLOSE_ALL 策略。</li>
 * </ol>
 *
 * <p>启动后依次点工具栏四个按钮，观察落点与关闭行为。
 */
public class ToastExample extends Application {


    @Override
    public void start(Stage stage) {
        ExampleHost host = new ExampleHost(stage, "ToastExample");

        host.addAction("右下（默认）", () ->
                toast(host, new PositionInsets(Pos.BOTTOM_RIGHT, 24, 48)));

        host.addAction("左上", () ->
                toast(host, new PositionInsets(Pos.TOP_LEFT, 24, 48)));
        host.addAction("下居中", () ->
                toast(host, new PositionInsets(Pos.BOTTOM_CENTER, 24, 48)));
        host.addAction("居中偏上（连续 3 条）", () -> {
            for (int i = 0; i < 3; i++) {
                toast(host, new PositionInsets(Pos.TOP_LEFT, 300, 60 + i * 70));
            }
        });

        host.addAction("收掉全部 Toast", () -> ToastHelper.dismissAll(host.manager()));

        host.onClose(() -> System.out.println("manager disposed"));
        host.show();
    }

    private static void toast(ExampleHost host, PositionInsets insets) {
        int n = host.manager().getTopHandle().isPresent() ? 0 : 0;   // 占位：仅示意可查询栈顶
        String text = "已保存 #" + System.identityHashCode(new Object()) % 100;

        Label label = new Label(text);
        label.setStyle("-fx-text-fill: white;");
        VBox box = new VBox(label);
        box.setStyle("-fx-padding: " + (8 + (n % 2)) + " 16;"
                + " -fx-background-color: rgba(30,30,30,0.92);"
                + " -fx-background-radius: 6;");

        ToastHelper.show(host.manager(), box, (handle, reason) ->
        {
            System.out.println("toast closed: " + reason);
            return DismissDecision.allow();
        }, insets);
    }

    public static void main(String[] args) {
        launch();                     // 必须走 launch：Stage 只能在 FX 线程创建
    }
}