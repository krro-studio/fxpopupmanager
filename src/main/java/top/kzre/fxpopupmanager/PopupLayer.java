package top.kzre.fxpopupmanager;

/**
 * 浮层层级。<b>本质是一个 int z-order</b>，数值越大越靠上；
 * 比较、排序、窗口 z 轴写入全部发生在这个 int 上。
 *
 * <p>这里的静态常量只是<b>约定好的预设档位</b>，不是封闭集合 ——
 * 需要自己的层级就直接 {@code new PopupLayer(250)}，
 * 或者用 {@link #of(double)}。管理器只认 int，不认实例身份。
 *
 * <p><b>不可变</b>：构造后 zOrder 不可改，因此可以安全地跨线程共享、
 * 也适合做 {@code PopupShowRequest} 的字段。
 */
public final class PopupLayer implements Comparable<PopupLayer> {

    /** 遮罩 / 蒙版层。模态对话框背后的暗色底、新手引导蒙版都用它。 */
    public static final PopupLayer MASK = new PopupLayer(1000);
    /** 普通面板层。弹窗、抽屉、浮动的复杂面板。 */
    public static final PopupLayer PANEL = new PopupLayer(1100);
    /** 提示层。气泡、下拉菜单、hover 浮窗 —— 必须能盖在面板之上。 */
    public static final PopupLayer POPOVER = new PopupLayer(1200);
    /** 模态层。需要用户立即响应的确认框。 */
    public static final PopupLayer MODAL = new PopupLayer(1300);
    /** 通知层。Toast 等被动提示，永远在最顶。 */
    public static final PopupLayer TOAST = new PopupLayer(1400);

    private final double zIndex;

    public PopupLayer( double zIndex) {
        this.zIndex = zIndex;
    }

    /** 工厂形式，语义等同构造器，链式调用时读起来更顺。 */
    public static PopupLayer of( double zOrder) {
        return new PopupLayer(zOrder);
    }

    public  double getZIndex() {
        return zIndex;
    }

    @Override
    public int compareTo(PopupLayer o) {
        return Double.compare(this.zIndex, o.zIndex);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PopupLayer that)) return false;
        return zIndex == that.zIndex;
    }

    @Override
    public int hashCode() {
        return Double.hashCode(zIndex);
    }

    @Override
    public String toString() {
        return "PopupLayer{zOrder=" + zIndex + '}';
    }
}