package top.kzre.fxpopupmanager.util;

import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Hyperlink;
import top.kzre.fxpopupmanager.PopupComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * 节点语义判断。与浮层形态无关，故不属于 {@link PopupComponent}。
 *
 * <p>判定器可增补：{@code NodeUtils.registerActionable(n -> n instanceof MyActionLink)}。
 */
public final class NodeUtils {

    private static final List<Predicate<Node>> ACTIONABLE = new ArrayList<>(List.of(
            n -> n instanceof ButtonBase,    // Button / ToggleButton / RadioButton / CheckBox 全族
            n -> n instanceof Hyperlink      // 不继承 ButtonBase，须单列
    ));

    private NodeUtils() {}

    public static void registerActionable(Predicate<Node> p) {
        ACTIONABLE.add(Objects.requireNonNull(p, "predicate"));
    }

    /**
     * 点击目标是否落在"会自行消费该点击"的控件上。
     * 沿父链上升，任一层命中即 true；任一层 disabled 即 false。
     */
    public static boolean isActionable(EventTarget target) {
        if (target instanceof Node node){
            for (Node n = node; n != null; n = n.getParent()) {
                if (n.isDisabled()) return false;
                for (Predicate<Node> p : ACTIONABLE) {
                    if (p.test(n)) return true;
                }
            }
        }

        return false;
    }
}