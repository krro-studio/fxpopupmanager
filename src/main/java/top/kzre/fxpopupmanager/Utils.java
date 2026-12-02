package top.kzre.fxpopupmanager;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.util.Duration;

public final class Utils {

    private Utils() {}

    private static final AnimationStrategy NO_ANIMATION = h -> new PauseTransition(Duration.ZERO);

    /** 无动画策略：每次新建一个零时长 {@link PauseTransition}。 */
    public static AnimationStrategy noAnimationStrategy() {
        return NO_ANIMATION;
    }

    /** 判断一个动画是否零时长（{@code DefaultPopupManager} 据此走同步快路径）。 */
    public static boolean isZeroDuration(Animation a) {
        if (a == null) return true;
        try {
            Duration d = a.getTotalDuration();
            return d != null && d.toSeconds() < 0.1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** 永远允许的 OnDismiss。 */
    public static OnDismiss alwaysDismiss() {
        return (h, r) -> DismissDecision.allow();
    }
}