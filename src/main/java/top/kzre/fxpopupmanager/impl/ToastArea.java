package top.kzre.fxpopupmanager.impl;

import javafx.animation.*;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.stage.Window;
import javafx.util.Duration;
import top.kzre.fxpopupmanager.*;

import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 现代 Toast 区域：队列 + 并发上限 + 堆叠排布 + 单条生命周期。
 *
 * <p><b>核心不变式 —— 逻辑死亡与视觉退场彻底解耦</b>：
 * <ul>
 *   <li><b>逻辑死亡是同步的</b>：{@code dismiss()} 返回时，{@code closed} 已置位、
 *       已从 {@code active} / {@code byKey} 摘除、{@code pump()} 已补位。
 *       <b>不等待任何动画。</b></li>
 *   <li><b>视觉退场是异步的</b>：节点留在原地播完淡出，播完自行从 Popup 移除。
 *       它持有一个废弃快照，动画结束时凭快照决定"删自己"还是"什么都不做"。</li>
 * </ul>
 * 因此动画时长<b>不影响</b>任何业务时序：队列补位、容量腾让、key 释放
 * 全部在 {@code dismiss()} 的同一调用栈内完成。
 *
 * <p><b>动作回调至多一次</b>：{@code actionFired} 在调用 {@code run()} <b>之前</b>置位，
 * 所以连点、动画期间点击、回调内部重入，全部在第一行就被挡掉。
 * 这不依赖任何 UI 状态 —— 按钮是否被禁用、节点是否在场景里，都与之无关。
 *
 * <p><b>策略</b>：固定 {@code OutsideClickAction.NONE} + {@code DismissPolicy.NONE}。
 * 不能沿用 {@code ToastHelper} 的 {@code CLOSE_ALL} —— 那会让用户点一下界面就收掉
 * 整片 Toast，而队列与计时器仍在跑，状态直接错乱。
 *
 * <p><b>线程</b>：所有方法须在 FX Application Thread 调用。
 * 本类<b>不做</b>任何跨线程包装 —— 越界就让它抛，那才是正确的信号；
 * 悄悄 {@code runLater} 只会把调用方的线程错误藏起来，还会让
 * {@code show()} 返回 empty 而实际上已经弹出，制造更难查的假象。
 */
public final class ToastArea {

    private static final Logger LOG = Logger.getLogger(ToastArea.class.getName());
    static { LOG.setLevel(Level.ALL); }

    private static final double DEFAULT_GAP = 10;
    private static final double FALLBACK_HEIGHT = 24;

    /** 堆叠方向。 */
    public enum Direction {
        /** 向屏幕下方生长（配 {@code Pos.TOP_*}）。 */
        DOWN,
        /** 向屏幕上方生长（配 {@code Pos.BOTTOM_*}，贴底场景默认）。 */
        UP
    }

    /** 队列已满时的策略。 */
    public enum OverflowPolicy {
        /** 拒绝新条目。 */
        REJECT,
        /** 挤掉最旧的一条（该条收到 {@link ToastDismissReason#EVICTED}）。 */
        EVICT_OLDEST
    }

    private final PopupManager manager;
    private final PositionInsets insets;
    private final ToastRenderer renderer;
    private final int contentCountLimit;
    private final int queueLimit;
    private final Direction direction;
    private final OverflowPolicy overflowPolicy;
    private final double gap;
    private final Duration enterDuration;
    private final Duration exitDuration;

    /** 存活（逻辑未死）的条目，按显示顺序：迭代首元素 = 最旧 = 区域起点。 */
    private final LinkedHashMap<Entry, javafx.stage.Popup> active = new LinkedHashMap<>();
    /** 等待中的描述。 */
    private final ArrayDeque<ToastSpec> pending = new ArrayDeque<>();
    /** key → 存活条目。 */
    private final Map<Object, Entry> byKey = new HashMap<>();

    private boolean disposed;

    private ToastArea(Builder b) {
        this.manager = Objects.requireNonNull(b.manager, "manager");
        this.insets = Objects.requireNonNull(b.insets, "insets");
        this.renderer = Objects.requireNonNull(b.renderer, "renderer");
        this.contentCountLimit = Math.max(1, b.contentCountLimit);
        this.queueLimit = Math.max(0, b.queueLimit);
        this.direction = Objects.requireNonNull(b.direction, "direction");
        this.overflowPolicy = Objects.requireNonNull(b.overflowPolicy, "overflowPolicy");
        this.gap = Math.max(0, b.gap);
        this.enterDuration = Objects.requireNonNull(b.enterDuration, "enterDuration");
        this.exitDuration = Objects.requireNonNull(b.exitDuration, "exitDuration");
    }

    public static Builder builder(PopupManager manager) {
        return new Builder(manager);
    }

    // ==================== 对外 API（均须 FX 线程） ====================

    /**
     * 显示一条 Toast。容量未满立即显示，否则入队。
     *
     * <p>返回 empty 的情形：区域已 dispose、owner 不可用、
     * 队列已满且策略为 {@link OverflowPolicy#REJECT}。
     */
    public Optional<ToastHandle> show(ToastSpec spec) {
        Objects.requireNonNull(spec, "spec");
        if (disposed || manager.getOwner().isEmpty()) return Optional.empty();

        if (spec.getKey() != null) {
            Entry existing = byKey.get(spec.getKey());
            if (existing != null) {
                // ① 去重替换：旧的逻辑上立刻死亡，内容当场换掉
                existing.replaceWith(spec);
                return Optional.of(existing);
            }
        }

        if (active.size() < contentCountLimit) {
            return Optional.of(present(spec));
        }

        if (overflowPolicy == OverflowPolicy.EVICT_OLDEST) {
            // 挤掉最旧 —— kill 是同步的，active 当场腾位，下面 present 立刻有空位
            active.keySet().iterator().next().kill(ToastDismissReason.EVICTED);
            return Optional.of(present(spec));
        }

        if (pending.size() >= queueLimit) {
            pending.pollFirst();
        }
        pending.addLast(spec);
        return Optional.empty();
    }

    /** 便捷过载。 */
    public Optional<ToastHandle> show(String message, ToastSpec.Severity severity) {
        return show(ToastSpec.message(message).severity(severity).build());
    }

    /** 关闭全部存活条目并清空队列。 */
    public void clear() {
        pending.clear();
        // kill 会改 active，先复制一份
        for (Entry e : new ArrayList<>(active.keySet())) {
            e.kill(ToastDismissReason.SHUTDOWN);
        }
    }

    public int activeCount() { return active.size(); }
    public int pendingCount() { return pending.size(); }

    /** 释放区域。之后 {@link #show} 恒返回 empty。 */
    public void dispose() {
        if (disposed) return;
        disposed = true;
        clear();
    }

    public boolean isDisposed() { return disposed; }

    // ==================== 内部：显示与补位 ====================

    private Entry present(ToastSpec spec) {
        Entry entry = new Entry(spec);
        Node content = entry.render(renderer);
        if (content == null) {
            throw new IllegalStateException("ToastRenderer 返回了 null: " + spec);
        }

        javafx.stage.Popup popup = new javafx.stage.Popup();
        popup.getContent().add(content);
        entry.attach(popup);

        Window owner = manager.getOwner().orElseThrow();
        Point2D at = insets.locate(owner, content.prefWidth(-1), content.prefHeight(-1));

        PopupHandle handle = manager.show(PopupShowRequest.builder()
                .popup(new Popup(popup))
                .layer(PopupLayer.TOAST)
                .anchor(null)
                .anchorX(at.getX())
                .anchorY(at.getY())
                .outsideClickAction(OutsideClickAction.NONE)
                .dismissPolicy(DismissPolicy.NONE)
                .enterAnimation(h -> playEnter(entry, content))
                .exitAnimation(h -> playExit(content))
                .build());

        entry.attachHandle(handle);
        active.put(entry, popup);                 // ← 逻辑登记
        if (spec.getKey() != null) byKey.put(spec.getKey(), entry);

        reflow();
        entry.startTimer();
        return entry;
    }

    /** 队列补位。<b>同步</b>：调用方刚 kill 完，空位已经真实存在。 */
    private void pump() {
        if (disposed) return;
        while (active.size() < contentCountLimit && !pending.isEmpty()) {
            present(pending.pollFirst());
        }
        reflow();
    }

    // ==================== 内部：排布与动画 ====================

    /**
     * 按真实高度重排存活条目。不假设等高 —— 长文本换行、带标题、
     * 带按钮的混排也不会错位。正在退场的节点不参与（它们已不在 active 里）。
     */
    private void reflow() {
        Window owner = manager.getOwner().orElse(null);
        if (owner == null) return;

        double originX = insets.locate(owner, 0, 0).getX();
        double cursor = insets.locate(owner, 0, 0).getY();

        for (javafx.stage.Popup popup : active.values()) {
            List<Node> c = popup.getContent();
            if (c.isEmpty()) continue;
            Node n = c.get(0);

            double h = n.getBoundsInLocal().getHeight();
            if (h <= 0) h = n.prefHeight(-1);
            if (h <= 0) h = FALLBACK_HEIGHT;

            popup.setX(originX);
            popup.setY(direction == Direction.DOWN ? cursor : cursor - h);
            cursor += direction == Direction.DOWN ? h + gap : -(h + gap);
        }
    }

    private Animation playEnter(Entry entry, Node n) {
        double from = direction == Direction.DOWN ? -12 : 12;
        n.setTranslateY(from);
        n.setOpacity(0);

        TranslateTransition move = new TranslateTransition(enterDuration, n);
        move.setFromY(from);
        move.setToY(0);

        FadeTransition fade = new FadeTransition(enterDuration, n);
        fade.setFromValue(0);
        fade.setToValue(1);

        return new ParallelTransition(move, fade);
    }

    /**
     * 退场动画，作用在<b>已被逻辑废弃的节点</b>上。
     *
     * <p>动画不持有任何逻辑：结束时只把节点从它自己的 Popup 里移除。
     * 结束时的快照校验保证不会误删已被别的内容占用的 Popup。
     */
    private Animation playExit(Node dying) {
        TranslateTransition move = new TranslateTransition(exitDuration, dying);
        move.setFromY(0);
        move.setToY(direction == Direction.DOWN ? -8 : 8);

        FadeTransition fade = new FadeTransition(exitDuration, dying);
        fade.setFromValue(dying.getOpacity());
        fade.setToValue(0);

        return new ParallelTransition(move, fade);
    }

    /** 动画收尾：把退场节点从它自己的 Popup 里摘掉。纯视觉清理。 */
    private void discard(javafx.stage.Popup snapshot, Node dying) {
        if (snapshot.getContent().size() == 1 && snapshot.getContent().get(0) == dying) {
            snapshot.getContent().clear();
        }
        // 否则：该 Popup 已被别的内容占用，什么都不做
    }

    // ==================== 条目 ====================

    /**
     * 存活条目的运行时状态。<b>包可见实现</b>，同时实现两个用户接口 ——
     * {@link ToastContext} 给渲染器，{@link ToastHandle} 给调用方。
     * 内部状态（计时器、平台对象、废弃标志）不出现在任何 public 接口上。
     */
    final class Entry implements ToastContext, ToastHandle {

        private ToastSpec spec;
        private Node content;
        private ToastDismissReason reason;
        private boolean closed;
        private boolean actionFired;

        private javafx.stage.Popup popup;
        private PopupHandle handle;
        private Timeline timer;

        Entry(ToastSpec spec) { this.spec = Objects.requireNonNull(spec, "spec"); }

        void attach(javafx.stage.Popup p) { this.popup = p; }
        void attachHandle(PopupHandle h) { this.handle = h; }

        Node render(ToastRenderer r) {
            Node n = r.render(spec, this);
            if (n == null) return null;
            this.content = n;
            return n;
        }

        // ---------- ToastContext 与 ToastHandle 共用的同一个 dismiss ----------
        // 两个接口都只声明无参 dismiss()，这里一个实现同时满足两者，无歧义。

        @Override public ToastSpec getSpec() { return spec; }
        @Override public ToastDismissReason getReason() { return reason; }
        @Override public boolean isClosed() { return closed; }

        @Override
        public void dismiss() {
            kill(ToastDismissReason.DISMISSED);
        }

        @Override
        public boolean fireAction() {
            if (closed || actionFired) return false;
            actionFired = true;                     // 先占住，再跑
            Runnable r = spec.getOnAction();
            boolean ok = true;
            try {
                r.run();
            } catch (RuntimeException e) {
                ok = false;
                LOG.log(Level.WARNING, "Toast action 回调抛出异常", e);
            } finally {
                if (spec.isCloseOnAction()) {
                    kill(ToastDismissReason.ACTION);   // 原因由调度层自己记
                }
            }
            if (!ok) {
                LOG.log(Level.FINE, "action 已强制关闭（回调曾抛异常）: {0}", spec.getActionLabel());
            }
            return true;
        }

        @Override public void resetTimeout() { if (!closed && !spec.isIndefinite()) startTimer(); }
        @Override public void pauseTimer() { stopTimer(); }
        @Override public void resumeTimer() { if (!closed && !spec.isIndefinite()) startTimer(); }

        // ---------- 逻辑死亡：同步、立即、不依赖动画 ----------

        /**
         * <b>逻辑死亡。同步完成全部状态清理后返回。</b>
         *
         * <p>返回的那一刻：{@code closed} 已置位、计时已停、已从
         * {@code active} / {@code byKey} 摘除、队列已补位。
         * 视觉上节点仍在原地播淡出，但它已经与调度毫无关系。
         */
        void kill(ToastDismissReason r) {
            if (closed) return;                        // 幂等：唯一的闸门
            closed = true;
            reason = Objects.requireNonNull(r, "reason");
            stopTimer();

            // ① 逻辑摘除 —— 立刻，同步
            active.remove(this);
            byKey.remove(spec.getKey(), this);

            // ② 视觉退场 —— 异步，自生自灭，不持有任何逻辑
            javafx.stage.Popup snapshot = popup;
            Node dying = content;
            if (snapshot != null && snapshot.isShowing()) {
                playExit(dying);                       // 播完由 discard 摘节点
                manager.close(handle, true);           // 管理器 hide 掉 Popup
                new Timeline(new KeyFrame(exitDuration, ev -> discard(snapshot, dying))).play();
            } else if (snapshot != null) {
                snapshot.getContent().clear();         // 没显示过：直接清，无动画可播
            }

            // ③ 补位 —— 立刻，不等动画
            reflow();
            pump();
        }

        /** 同 key 替换：换 spec、重建节点、重置计时。旧的当场消失，不播退场。 */
        void replaceWith(ToastSpec next) {
            this.spec = Objects.requireNonNull(next, "spec");
            this.actionFired = false;                  // 新内容，重新给一次触发机会
            Node n = render(renderer);
            if (n == null) return;
            popup.getContent().setAll(n);              // 旧节点当场离开场景图
            reflow();
            startTimer();
        }

        // ---------- 计时 ----------

        void startTimer() {
            stopTimer();
            if (closed || spec.isIndefinite()) return;
            timer = new Timeline(new javafx.animation.KeyFrame(
                    spec.getDuration(), e -> kill(ToastDismissReason.TIMEOUT)));
            timer.play();
        }

        private void stopTimer() {
            if (timer != null) {
                timer.stop();
                timer = null;
            }
        }
    }

    // ==================== Builder ====================

    public static final class Builder {

        private final PopupManager manager;
        private PositionInsets insets = new PositionInsets(
                javafx.geometry.Pos.BOTTOM_RIGHT, 24, 48);
        private ToastRenderer renderer = ToastRenderer.defaultRenderer();
        private int contentCountLimit = 3;
        private int queueLimit = 50;
        private Direction direction = Direction.UP;
        private OverflowPolicy overflowPolicy = OverflowPolicy.EVICT_OLDEST;
        private double gap = DEFAULT_GAP;
        private Duration enterDuration = Duration.millis(200);
        private Duration exitDuration = Duration.millis(150);

        private Builder(PopupManager manager) {
            this.manager = Objects.requireNonNull(manager, "manager");
        }

        public Builder insets(PositionInsets v) { this.insets = v; return this; }
        public Builder renderer(ToastRenderer v) { this.renderer = v; return this; }

        public Builder contentCountLimit(int v) {
            if (v < 1) throw new IllegalArgumentException("contentCountLimit >= 1");
            this.contentCountLimit = v;
            return this;
        }

        public Builder queueLimit(int v) {
            if (v < 0) throw new IllegalArgumentException("queueLimit >= 0");
            this.queueLimit = v;
            return this;
        }

        public Builder direction(Direction v) { this.direction = v; return this; }
        public Builder overflow(OverflowPolicy v) { this.overflowPolicy = v; return this; }

        public Builder gap(double v) { this.gap = Math.max(0, v); return this; }

        public Builder animation(Duration enter, Duration exit) {
            this.enterDuration = Objects.requireNonNull(enter, "enter");
            this.exitDuration = Objects.requireNonNull(exit, "exit");
            return this;
        }

        public ToastArea build() {
            return new ToastArea(this);
        }
    }
}