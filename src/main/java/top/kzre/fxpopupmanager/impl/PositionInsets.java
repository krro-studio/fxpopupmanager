package top.kzre.fxpopupmanager.impl;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.stage.Window;

import java.util.Objects;

/**
 * 贴边位置 + 两条边的内缩间距。<b>不可变值对象</b>。
 *
 * <p>直接复用 JavaFX 的 {@link Pos}，不另造枚举。{@code Pos} 是
 * {@link javafx.geometry.VPos} × {@link javafx.geometry.HPos} 的组合，
 * 因此判定一律<b>拆轴</b>做，不枚举九个常量 —— 那样既冗长又会在
 * JavaFX 新增常量时静默漏判。
 *
 * <p><b>BASELINE 归一化</b>：{@code VPos.BASELINE}（及其三个横向变体）
 * 在浮层定位里没有意义，统一按 {@code CENTER} 处理 —— 见
 * {@link #vpos()}。{@code HPos} 无 BASELINE，无需处理。
 *
 * <p>{@link #isCorner()} 为 true 仅当<b>两个轴都不是 CENTER</b>，即四个角。
 * 边中点（如 {@code Pos.TOP}）与正中（{@code Pos.CENTER}）不算角。
 */
public final class PositionInsets {

    private final Pos position;
    private final double horizontal;
    private final double vertical;

    /**
     * @param position   贴附位置，恒非 null
     * @param horizontal 距左/右边缘的内缩（贴左时从左边缘算，贴右时从右边缘算，居中时忽略）
     * @param vertical   距上/下边缘的内缩（贴顶/底时生效，居中时忽略）
     */
    public PositionInsets(Pos position, double horizontal, double vertical) {
        this.position = Objects.requireNonNull(position, "position");
        if (horizontal < 0 || vertical < 0) {
            throw new IllegalArgumentException("insets must be >= 0");
        }
        this.horizontal = horizontal;
        this.vertical = vertical;
    }

    public Pos getPosition() {
        return position;
    }

    public double getHorizontal() {
        return horizontal;
    }

    public double getVertical() {
        return vertical;
    }

    // ==================== 拆轴判定（唯一真源） ====================

    /** 纵向：{@code BASELINE} 视为 {@code CENTER}。 */
    public javafx.geometry.VPos vpos() {
        javafx.geometry.VPos v = position.getVpos();
        return v == javafx.geometry.VPos.BASELINE ? javafx.geometry.VPos.CENTER : v;
    }

    /** 横向。{@code HPos} 无 BASELINE，原样返回。 */
    public javafx.geometry.HPos hpos() {
        return position.getHpos();
    }

    public boolean isTop() {
        return vpos() == javafx.geometry.VPos.TOP;
    }

    public boolean isBottom() {
        return vpos() == javafx.geometry.VPos.BOTTOM;
    }

    public boolean isLeft() {
        return hpos() == javafx.geometry.HPos.LEFT;
    }

    public boolean isRight() {
        return hpos() == javafx.geometry.HPos.RIGHT;
    }

    /** 纵向居中（含 BASELINE 归一化后的结果）。 */
    public boolean isVCentered() {
        return vpos() == javafx.geometry.VPos.CENTER;
    }

    /** 横向居中。 */
    public boolean isHCentered() {
        return hpos() == javafx.geometry.HPos.CENTER;
    }

    /** 正中。 */
    public boolean isCenter() {
        return isVCentered() && isHCentered();
    }

    /** 四角：两个轴都不居中。 */
    public boolean isCorner() {
        return !isVCentered() && !isHCentered();
    }

    // ==================== 定位计算 ====================
    // 坐标运算收在这里 —— 谁持有数据谁做运算，
    // 调用方（ToastHelper）只调结果，不再自己写三元表达式。

    /**
     * 内容左上角屏幕坐标。
     *
     * @param owner  宿主窗口
     * @param width  内容宽度，&lt;= 0 时按 0 处理（贴右/居中会偏，调用方应给真实值）
     * @param height 内容高度，同上
     */
    public Point2D locate(Window owner, double width, double height) {
        Objects.requireNonNull(owner, "owner");
        double w = Math.max(0, width);
        double h = Math.max(0, height);

        double x;
        if (isRight()) x = owner.getX() + owner.getWidth() - horizontal - w;
        else if (isLeft()) x = owner.getX() + horizontal;
        else x = owner.getX() + (owner.getWidth() - w) / 2.0;   // CENTER：忽略 horizontal

        double y;
        if (isBottom()) y = owner.getY() + owner.getHeight() - vertical - h;
        else if (isTop()) y = owner.getY() + vertical;
        else y = owner.getY() + (owner.getHeight() - h) / 2.0;  // CENTER：忽略 vertical

        return new Point2D(x, y);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PositionInsets that)) return false;
        return Double.compare(that.horizontal, horizontal) == 0
                && Double.compare(that.vertical, vertical) == 0
                && position == that.position;
    }

    @Override
    public int hashCode() {
        return Objects.hash(position, horizontal, vertical);
    }

    @Override
    public String toString() {
        return "PositionInsets{position=" + position
                + ", horizontal=" + horizontal + ", vertical=" + vertical + '}';
    }
}