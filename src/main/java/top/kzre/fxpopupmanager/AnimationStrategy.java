package top.kzre.fxpopupmanager;

import javafx.animation.Animation;

/**
 * 动画工厂。每次调用应返回<b>新实例</b>（{@code Animation} 有状态，{@code onFinished} 是单值属性）。
 */
@FunctionalInterface
public interface AnimationStrategy {

    /**
     * 为指定浮层创建动画。允许返回 {@code null}（等价于无动画，走同步快路径）。
     */
    Animation create(PopupHandle handle);
}