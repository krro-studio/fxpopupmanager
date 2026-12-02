package top.kzre.fxpopupmanager;

import javafx.scene.Node;

import java.util.Objects;
import java.util.Optional;

/**
 * 一次 show 所需的全部信息。<b>每一项都是调用方独有、管理器无法推导的事实</b>。
 */
public final class PopupShowRequest {

    private final PopupComponent popup;
    private final PopupHandle parentHandle;
    private final PopupLayer layer;
    private final Node anchorNode;
    private final double anchorX;
    private final double anchorY;
    private final DismissPolicy dismissPolicy;
    private final OutsideClickAction outsideClickAction;
    private final ParentClickAction parentClickAction;
    private final OnDismiss onDismiss;
    private final AnimationStrategy enterAnimation;
    private final AnimationStrategy exitAnimation;

    private PopupShowRequest(PopupComponent popup, PopupHandle parentHandle, PopupLayer layer,
                             Node anchorNode, double anchorX, double anchorY,
                             DismissPolicy dismissPolicy, OutsideClickAction outsideClickAction,
                             ParentClickAction parentClickAction, OnDismiss onDismiss,
                             AnimationStrategy enterAnimation, AnimationStrategy exitAnimation) {
        this.popup = popup;
        this.parentHandle = parentHandle;
        this.layer = layer;
        this.anchorNode = anchorNode;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.dismissPolicy = dismissPolicy;
        this.outsideClickAction = outsideClickAction;
        this.parentClickAction = parentClickAction;
        this.onDismiss = onDismiss;
        this.enterAnimation = enterAnimation;
        this.exitAnimation = exitAnimation;
    }

    public PopupComponent getPopup() {
        return popup;
    }

    public Optional<PopupHandle> getParentHandle() {
        return Optional.ofNullable(parentHandle);
    }

    public PopupLayer getLayer() {
        return layer;
    }

    public Optional<Node> getAnchorNode() {
        return Optional.ofNullable(anchorNode);
    }

    public double getAnchorX() {
        return anchorX;
    }

    public double getAnchorY() {
        return anchorY;
    }

    public DismissPolicy getDismissPolicy() {
        return dismissPolicy;
    }

    public OutsideClickAction getOutsideClickAction() {
        return outsideClickAction;
    }

    public ParentClickAction getParentClickAction() {
        return parentClickAction;
    }

    public Optional<OnDismiss> getOnDismiss() {
        return Optional.ofNullable(onDismiss);
    }

    public Optional<AnimationStrategy> getEnterAnimation() {
        return Optional.ofNullable(enterAnimation);
    }

    public Optional<AnimationStrategy> getExitAnimation() {
        return Optional.ofNullable(exitAnimation);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private PopupComponent popup;
        private PopupHandle parentHandle;
        private PopupLayer layer = PopupLayer.PANEL;
        private Node anchorNode;
        private double anchorX = 0, anchorY = 0;
        private DismissPolicy dismissPolicy = DismissPolicy.AUTO;
        private OutsideClickAction outsideClickAction = OutsideClickAction.CLOSE_ALL;
        private ParentClickAction parentClickAction = ParentClickAction.CLOSE_DESCENDANTS;
        private OnDismiss onDismiss;
        private AnimationStrategy enterAnimation;
        private AnimationStrategy exitAnimation;

        public Builder popup(PopupComponent p) {
            this.popup = p;
            return this;
        }

        public Builder parentHandle(PopupHandle h) {
            this.parentHandle = h;
            return this;
        }

        public Builder layer(PopupLayer l) {
            this.layer = l;
            return this;
        }

        public Builder anchor(Node n) {
            this.anchorNode = n;
            return this;
        }

        public Builder anchorX(double a) {
            this.anchorX = a;
            return this;
        }

        public Builder anchorY(double a) {
            this.anchorY = a;
            return this;
        }


        public Builder at(double x, double y) {
            this.anchorX = x;
            this.anchorY = y;
            return this;
        }

        public Builder dismissPolicy(DismissPolicy p) {
            this.dismissPolicy = p;
            return this;
        }

        public Builder outsideClickAction(OutsideClickAction a) {
            this.outsideClickAction = a;
            return this;
        }

        public Builder parentClickAction(ParentClickAction a) {
            this.parentClickAction = a;
            return this;
        }

        public Builder onDismiss(OnDismiss d) {
            this.onDismiss = d;
            return this;
        }

        public Builder enterAnimation(AnimationStrategy s) {
            this.enterAnimation = s;
            return this;
        }

        public Builder exitAnimation(AnimationStrategy s) {
            this.exitAnimation = s;
            return this;
        }

        public PopupShowRequest build() {
            Objects.requireNonNull(popup, "popup");
            Objects.requireNonNull(layer, "layer");
            return new PopupShowRequest(popup, parentHandle, layer, anchorNode, anchorX, anchorY,
                    dismissPolicy, outsideClickAction, parentClickAction, onDismiss,
                    enterAnimation, exitAnimation);
        }
    }
}