package top.kzre.fxpopupmanager.util;

import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Window;

import java.util.List;

/**
 * 屏幕边界裁剪工具。
 *
 * <p>处理：多显示器下按窗口中心选屏、负坐标屏幕（macOS 副屏 / 用户把副屏拖到主屏左侧）、
 * Stage 型浮层超出 {@link Screen#getVisualBounds()} 时修正。
 */
public final class ScreenUtil {

    private ScreenUtil() {
    }

    public static void clampToScreen(Window window) {
        if (window == null || !window.isShowing()) {
            return;
        }
        double x = window.getX();
        double y = window.getY();
        double w = window.getWidth();
        double h = window.getHeight();

        Screen screen = findBestScreen(x, y, w, h);
        Rectangle2D vb = screen.getVisualBounds();

        if (w <= vb.getWidth()) {
            if (x < vb.getMinX()) {
                x = vb.getMinX();
            }
            if (x + w > vb.getMaxX()) {
                x = vb.getMaxX() - w;
            }
        }
        if (h <= vb.getHeight()) {
            if (y < vb.getMinY()) {
                y = vb.getMinY();
            }
            if (y + h > vb.getMaxY()) {
                y = vb.getMaxY() - h;
            }
        }
        if (window.getX() != x) {
            window.setX(x);
        }
        if (window.getY() != y) {
            window.setY(y);
        }
    }

    private static Screen findBestScreen(double x, double y, double w, double h) {
        List<Screen> screens = Screen.getScreensForRectangle(x, y, w, h);
        if (!screens.isEmpty()) {
            return screens.get(0);
        }
        screens = Screen.getScreensForRectangle(x + w / 2, y + h / 2, 1, 1);
        return screens.isEmpty() ? Screen.getPrimary() : screens.get(0);
    }
}
