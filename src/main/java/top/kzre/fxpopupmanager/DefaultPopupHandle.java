package top.kzre.fxpopupmanager;

import javafx.scene.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@link PopupHandle} 默认实现。<b>一次性</b>：一次 show 一个实例，close 后永久作废。
 *
 * <p>{@link #close()} 是包私有 —— 用户只能通过 {@link PopupManager#close} 触发完整关闭流程；
 * 直接调它只会翻标志位、跑 closeHooks，既不 hide 窗口也不跑 exitHooks。
 */
public class DefaultPopupHandle implements PopupHandle {

    private final PopupComponent popup;
    private final long seq;
    private final PopupLayer layer;

    private final DefaultPopupHandle parent;
    private final List<DefaultPopupHandle> children = new ArrayList<>();

    private final Node anchorNode;
    private final ParentClickAction parentClickAction;
    private final OutsideClickAction outsideClickAction;
    private final DismissPolicy dismissPolicy;
    private final OnDismiss onDismiss;
    private final AnimationStrategy enterAnimationStrategy;
    private final AnimationStrategy exitAnimationStrategy;

    private final List<Runnable> onCloseHooks = new ArrayList<>();
    private final List<Runnable> onExitHooks = new ArrayList<>();

    private volatile boolean closed = false;

    DefaultPopupHandle(PopupComponent popup,
                       long seq,
                       PopupLayer layer,
                       DefaultPopupHandle parent,
                       Node anchorNode,
                       ParentClickAction parentClickAction,
                       OutsideClickAction outsideClickAction,
                       DismissPolicy dismissPolicy,
                       OnDismiss onDismiss,
                       AnimationStrategy enterAnimationStrategy,
                       AnimationStrategy exitAnimationStrategy) {
        this.popup = popup;
        this.seq = seq;
        this.layer = layer;
        this.parent = parent;
        this.anchorNode = anchorNode;
        this.parentClickAction = parentClickAction;
        this.outsideClickAction = outsideClickAction;
        this.dismissPolicy = dismissPolicy;
        this.onDismiss = onDismiss;
        this.enterAnimationStrategy = enterAnimationStrategy;
        this.exitAnimationStrategy = exitAnimationStrategy;
    }

    // ---------------- PopupHandle ----------------

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public PopupComponent getPopup() {
        return popup;
    }

    @Override
    public long getSeq() {
        return seq;
    }

    @Override
    public PopupLayer getLayer() {
        return layer;
    }

    @Override
    public Optional<Node> getAnchorNode() {
        return Optional.ofNullable(anchorNode);
    }

    @Override
    public ParentClickAction getParentClickAction() {
        return parentClickAction;
    }

    @Override
    public OutsideClickAction getOutsideClickAction() {
        return outsideClickAction;
    }

    @Override
    public DismissPolicy getDismissPolicy() {
        return dismissPolicy;
    }

    @Override
    public OnDismiss getOnDismiss() {
        return onDismiss;
    }

    @Override
    public void addOnCloseHook(Runnable onClose) {
        if (onClose != null) onCloseHooks.add(onClose);
    }

    @Override
    public void addOnExitHook(Runnable onExit) {
        if (onExit != null) onExitHooks.add(onExit);
    }

    // ---------------- 管理器内部 ----------------

    /**
     * 逻辑关闭：翻标志 + 同步跑 closeHooks。包私有，仅 DefaultPopupManager 调用。
     */
    void close() {
        if (closed) return;
        closed = true;
        for (Runnable r : onCloseHooks) runQuietly(r, "onCloseHook");
    }

    /**
     * 物理退出后调用。幂等。
     */
    void invokeOnExitHooks() {
        for (Runnable r : onExitHooks) runQuietly(r, "onExitHook");
    }

    private static void runQuietly(Runnable r, String what) {
        try {
            r.run();
        } catch (RuntimeException ex) {
            System.err.println("[PopupHandle] " + what + " failed: " + ex);
            ex.printStackTrace();
        }
    }

    AnimationStrategy enterAnimationStrategy() {
        return enterAnimationStrategy;
    }

    AnimationStrategy exitAnimationStrategy() {
        return exitAnimationStrategy;
    }

    Optional<DefaultPopupHandle> getParent() {
        return Optional.ofNullable(parent);
    }

    List<DefaultPopupHandle> getChildren() {
        return Collections.unmodifiableList(children);
    }

    void addChild(DefaultPopupHandle c) {
        children.add(c);
    }

    void removeChild(DefaultPopupHandle c) {
        children.remove(c);
    }

    // ---------------- Builder ----------------

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private PopupComponent popup;
        private Long seq;
        private PopupLayer layer;
        private DefaultPopupHandle parent;
        private Node anchorNode;
        private ParentClickAction parentClickAction = ParentClickAction.CLOSE_DESCENDANTS;
        private OutsideClickAction outsideClickAction = OutsideClickAction.CLOSE_ALL;
        private DismissPolicy dismissPolicy = DismissPolicy.AUTO;
        private OnDismiss onDismiss;
        private AnimationStrategy enterAnimationStrategy;
        private AnimationStrategy exitAnimationStrategy;

        public Builder popup(PopupComponent p) {
            this.popup = p;
            return this;
        }

        public Builder seq(long s) {
            this.seq = s;
            return this;
        }

        public Builder layer(PopupLayer l) {
            this.layer = l;
            return this;
        }

        public Builder parent(DefaultPopupHandle p) {
            this.parent = p;
            return this;
        }

        public Builder anchorNode(Node n) {
            this.anchorNode = n;
            return this;
        }

        public Builder parentClickAction(ParentClickAction a) {
            this.parentClickAction = a;
            return this;
        }

        public Builder outsideClickAction(OutsideClickAction a) {
            this.outsideClickAction = a;
            return this;
        }

        public Builder dismissPolicy(DismissPolicy p) {
            this.dismissPolicy = p;
            return this;
        }

        public Builder onDismiss(OnDismiss d) {
            this.onDismiss = d;
            return this;
        }

        public Builder enterAnimationStrategy(AnimationStrategy s) {
            this.enterAnimationStrategy = s;
            return this;
        }

        public Builder exitAnimationStrategy(AnimationStrategy s) {
            this.exitAnimationStrategy = s;
            return this;
        }

        public DefaultPopupHandle build() {
            Objects.requireNonNull(popup, "popup");
            Objects.requireNonNull(seq, "seq");
            Objects.requireNonNull(layer, "layer");
            Objects.requireNonNull(dismissPolicy, "dismissPolicy");
            OnDismiss effectiveOnDismiss = (onDismiss != null) ? onDismiss : Utils.alwaysDismiss();
            return new DefaultPopupHandle(popup, seq, layer, parent, anchorNode,
                    parentClickAction, outsideClickAction, dismissPolicy, effectiveOnDismiss,
                    enterAnimationStrategy, exitAnimationStrategy);
        }
    }
}