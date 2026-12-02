package top.kzre.fxpopupmanager.impl;

import javafx.scene.Node;

/**
 * 把 {@link ToastSpec} 渲染成节点，并用 {@link ToastContext} 接回交互。
 *
 * <p><b>契约</b>：实现者只管画和接线。把动作按钮接到 {@code ctx.fireAction()}、
 * 关闭按钮接到 {@code ctx.dismiss()} 即可 —— 去重、幂等、生命周期
 * 全部由区域负责，渲染器不写任何状态判断。
 */
public interface ToastRenderer {

    /**
     * @param spec 要显示的描述
     * @param ctx  该条的用户视图，永不为 {@code null}
     * @return 内容节点；返回 {@code null} 表示跳过这条
     */
    Node render(ToastSpec spec, ToastContext ctx);

    /** 默认渲染器（Material 风格胶囊）。 */
    static ToastRenderer defaultRenderer() {
        return new DefaultToastRenderer();
    }
}