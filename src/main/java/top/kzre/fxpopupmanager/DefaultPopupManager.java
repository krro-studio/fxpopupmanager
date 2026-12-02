package top.kzre.fxpopupmanager;

import javafx.animation.Animation;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import top.kzre.fxpopupmanager.util.NodeUtils;
import top.kzre.fxpopupmanager.util.ScreenUtil;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * {@link PopupManager} 默认实现。四件事：层级管理、关闭链、用户发起的关闭、程序发起的关闭。
 *
 * <p><b>线程</b>：所有句柄级操作须在 FX Application Thread 调用。
 * {@link #dispose()} 可跨线程，内部切到 FX 线程并同步等待完成。
 */
public class DefaultPopupManager implements PopupManager {

    private static final Logger LOG = Logger.getLogger(DefaultPopupManager.class.getName());

    private final WindowFocusTracker windowFocusTracker;
    private final AnimationStrategy defaultEnterStrategy;
    private final AnimationStrategy defaultExitStrategy;
    private final WeakReference<Window> ownerRef;
    private final boolean restoreFocusAfterDismissed;
    private final LayerStack layerStack = new LayerStack();

    private long seq = 0;
    private volatile boolean disposed = false;

    /** 防止自身 popup.hide() 同步派发的 WINDOW_HIDDEN 被误判成"用户关窗"。 */
    private boolean hidingSelf = false;

    // ---------------- 外部点击：owner Scene 上唯一的点击监听 ----------------

    private EventHandler<MouseEvent> ownerClickFilter;
    private boolean ownerClickInstalled = false;

    /**
     * 被父层点击逻辑"延后一拍"处理过的事件序号。
     * 用于让同一次点击不再被外部点击判定重复消费（按序号比，不按时间猜）。
     */
    private long deferredParentClickSeq = -1;

    private DefaultPopupManager(Window owner,
                                AnimationStrategy defaultEnterStrategy,
                                AnimationStrategy defaultExitStrategy,
                                boolean restoreFocusAfterDismissed) {
        this.ownerRef = new WeakReference<>(owner);
        this.defaultEnterStrategy = defaultEnterStrategy;
        this.defaultExitStrategy = defaultExitStrategy;
        this.restoreFocusAfterDismissed = restoreFocusAfterDismissed;
        this.windowFocusTracker = new WindowFocusTracker();
    }

    private long allocSeq() {
        return seq++;
    }

    // ==================== 显示 ====================

    @Override
    public PopupHandle show(PopupShowRequest request) {
        requireFxApplicationThread();
        checkOwnerAlive();
        requireAlive();
        Objects.requireNonNull(request, "request");
        return doShow(request);
    }

    private PopupHandle doShow(PopupShowRequest request) {
        DefaultPopupHandle handle = createHandleAttached(request);
        layerStack.push(handle);

        Window host = request.getPopup().hostWindow().orElse(null);
        if (host != null) windowFocusTracker.track(host);

        installWindowHideHandler(handle);
        installParentClick(handle);
        installStageClamp(handle, host);
        ensureOwnerClickFilter();

        // 定位信息经默认方法交给组件，管理器不认识具体形态
        handle.getPopup().locate(
                request.getAnchorNode().orElse(null),
                request.getAnchorX(),
                request.getAnchorY());

        handle.getPopup().show(this);
        applyWindowZIndex();                 // 窗口此刻才存在，再结算层级
        playEnterAnimation(handle);
        return handle;
    }

    private DefaultPopupHandle createHandleAttached(PopupShowRequest request) {
        Optional<PopupHandle> parentOptional = request.getParentHandle();

        DefaultPopupHandle.Builder builder
                = DefaultPopupHandle.builder()
                .seq(allocSeq())
                .popup(request.getPopup())
                .parentClickAction(request.getParentClickAction())
                .anchorNode(request.getAnchorNode().orElse(null))
                .dismissPolicy(request.getDismissPolicy())
                .outsideClickAction(request.getOutsideClickAction())
                .layer(request.getLayer())
                .enterAnimationStrategy(request.getEnterAnimation().orElse(null))
                .exitAnimationStrategy(request.getExitAnimation().orElse(null))
                .onDismiss(request.getOnDismiss().orElse(null));

        parentOptional.ifPresent(parentHandle -> {
            builder.parent((DefaultPopupHandle) parentHandle);
        });
        DefaultPopupHandle handle = builder.build();
        parentOptional.ifPresent(
                parentHandle -> ((DefaultPopupHandle) parentHandle).addChild(handle));

        return handle;
    }

    private void playEnterAnimation(DefaultPopupHandle handle) {
        Animation anim = resolveAnimation(
                handle.enterAnimationStrategy(), defaultEnterStrategy, handle);
        if (anim == null) return;
        try {
            anim.play();
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "enter animation failed for " + handle, ex);
        }
    }

    private Animation resolveAnimation(AnimationStrategy specific,
                                       AnimationStrategy fallback,
                                       DefaultPopupHandle handle) {
        AnimationStrategy s = (specific != null) ? specific : fallback;
        return (s == null) ? null : s.create(handle);
    }

    // ==================== 监听器安装（形态判断全在 PopupComponent） ====================

    private void installWindowHideHandler(DefaultPopupHandle handle) {
        Window w = handle.getPopup().hostWindow().orElse(null);
        if (w == null) return;
        EventHandler<WindowEvent> hideSync = e -> {
            if (hidingSelf) return;                    // 自己发起的 hide，不当作"用户关窗"
            closePopupImplicit(handle, CloseReason.WINDOW_HIDDEN);
        };
        Runnable unregister = handle.getPopup().onHidden(hideSync);
        handle.addOnCloseHook(() -> {
            unregister.run();
            windowFocusTracker.untrack(w);
        });
    }

    /**
     * 父层点击收子层。监听的挂载与迁移全权交给 {@link PopupComponent#onInteractionRoot}。
     *
     * <p>这里只处理"点在父浮层<b>窗口内部</b>"的情况；
     * "点在父浮层 anchor 上"与"点在主界面上"统一由 owner Scene 的那一个 filter 处理。
     */
    private void installParentClick(DefaultPopupHandle handle) {
        if (handle.getParentClickAction() != ParentClickAction.CLOSE_DESCENDANTS) return;
        EventHandler<MouseEvent> onClick = event -> onPopupContentPressed(handle, event);
        Runnable registration = handle.getPopup().onInteractionRoot(new RootAttachment() {
            @Override
            public void onAttach(Node root) {
                root.addEventHandler(MouseEvent.MOUSE_PRESSED, onClick);
            }

            @Override
            public void onDetach(Node root) {
                root.removeEventHandler(MouseEvent.MOUSE_PRESSED, onClick);
            }
        });
        handle.addOnCloseHook(registration);
    }

    /** 点击落在某浮层<b>内容</b>上：收它的子层。 */
    private void onPopupContentPressed(DefaultPopupHandle handle, MouseEvent event) {
        if (handle.isClosed()) return;
        DefaultPopupHandle[] kids = handle.getChildren().toArray(new DefaultPopupHandle[0]);
        if (kids.length == 0) return;

        if (NodeUtils.isActionable(event.getTarget())) {
            // 目标自身会消费点击：延后一拍，让子层先处理完自己的事件。
            // 记下这一拍的序号，让 owner Scene 的 filter 不再把同一次点击当外部点击。
            deferredParentClickSeq = allocSeq();
            long ticket = deferredParentClickSeq;
            Platform.runLater(() -> {
                if (disposed) return;
                if (deferredParentClickSeq != ticket) return;   // 已有更新的处理，放弃
                DefaultPopupHandle top = layerStack.peekAlive().orElse(null);
                if (top == null) return;
                for (DefaultPopupHandle c : top.getChildren().toArray(new DefaultPopupHandle[0])) {
                    closePopupImplicit(c, CloseReason.PARENT_CLOSED);
                }
            });
        } else {
            for (DefaultPopupHandle c : kids) {
                closePopupImplicit(c, CloseReason.PARENT_CLOSED);
            }
        }
    }

    /**
     * 把 Stage 夹在屏幕范围内。仅 Stage 有意义，其余形态调用无害。
     */
    private void installStageClamp(DefaultPopupHandle handle, Window stage) {
        if (stage == null) return;
        EventHandler<WindowEvent> clamp = e -> ScreenUtil.clampToScreen(stage);
        stage.addEventHandler(WindowEvent.WINDOW_SHOWN, clamp);
        handle.addOnCloseHook(() -> stage.removeEventHandler(WindowEvent.WINDOW_SHOWN, clamp));
    }

    /** 按 zOrder + seq 升序遍历逐个请求置前；组件内部自行判断是否已最前（防闪屏）。 */
    private void applyWindowZIndex() {
        for (DefaultPopupHandle h : layerStack.aliveWindowsByZIndex()) {
            runQuietly(() -> h.getPopup().toFront(this));
        }
    }


    // ==================== 外部点击（owner Scene 上唯一的点击监听） ====================

    /**
     * 在 owner Scene 上装<b>唯一</b>的 MOUSE_PRESSED 过滤器，幂等。
     *
     * <p>点击能派发到 owner Scene，本身就意味着它没有命中任何浮层窗口 —— 这已经足以判定
     * "点在浮层之外"，因此<b>不需要</b>任何时间宽限期去区分"打开浮层的那一次点击"：
     * 那一次点击的 target 必然在某个存活浮层的 anchor 子树里，由 {@link #classifyOwnerClick}
     * 按事件事实识别，而不是靠猜时间。
     *
     * <p>Scene 尚未创建时，退化为下一拍再试一次，同样不需要宽限期。
     */
    private void ensureOwnerClickFilter() {
        if (ownerClickInstalled || disposed) return;
        Scene scene = ownerScene();
        if (scene == null) {
            // owner 还没有 Scene（Stage 未 show / 未 setScene）：下一拍再挂，只试这一次
            Platform.runLater(() -> {
                if (!ownerClickInstalled && !disposed) ensureOwnerClickFilter();
            });
            return;
        }
        ownerClickFilter = this::onOwnerScenePressed;
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, ownerClickFilter);
        ownerClickInstalled = true;
    }

    private void removeOwnerClickFilter() {
        if (!ownerClickInstalled || ownerClickFilter == null) return;
        Scene scene = ownerScene();
        if (scene != null) scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, ownerClickFilter);
        ownerClickInstalled = false;
        ownerClickFilter = null;
    }

    private Scene ownerScene() {
        Window w = ownerRef.get();
        if (w instanceof Stage stage) return stage.getScene();
        return null;    // 非 Stage owner 无 Scene，外部点击判定不可用（见类 javadoc 限制）
    }

    private void onOwnerScenePressed(MouseEvent e) {
        if (disposed) return;
        if (!(e.getTarget() instanceof Node target)) return;

        // 父层点击逻辑已在本次事件上"延后一拍"处理过 → 不重复消费
        if (deferredParentClickSeq >= 0) {
            deferredParentClickSeq = -1;
            return;
        }

        DefaultPopupHandle owner = classifyOwnerClick(target);
        if (owner != null) {
            // 点在某个存活浮层的 anchor 子树上：按该浮层的父层点击语义处理
            if (owner.getParentClickAction() == ParentClickAction.CLOSE_DESCENDANTS) {
                for (DefaultPopupHandle c : owner.getChildren().toArray(new DefaultPopupHandle[0])) {
                    closePopupImplicit(c, CloseReason.PARENT_CLOSED);
                }
            }
            return;
        }

        // 焦点仍在某层浮层上（浮层窗口内部被点到，只是事件冒泡到了 owner）→ 不算外部点击
        if (windowFocusTracker.anyFocus()) return;

        handleOutsideClick();
    }

    /**
     * 判断这次点击是否落在某个存活浮层的 anchor 子树里，是则返回该浮层（栈顶优先）。
     * 一次遍历完成，不再有两个方法各扫一遍。
     */
    private DefaultPopupHandle classifyOwnerClick(Node target) {
        for (DefaultPopupHandle h : layerStack.aliveTopDown()) {
            Node anchor = h.getAnchorNode().orElse(null);
            if (anchor != null && isAncestor(anchor, target)) return h;
        }
        return null;
    }

    private static boolean isAncestor(Node ancestor, Node n) {
        for (Node c = n; c != null; c = c.getParent()) {
            if (c == ancestor) return true;
        }
        return false;
    }

    /**
     * 按<b>栈顶</b>浮层的外部点击策略执行。
     *
     * <p>策略由用户在 show 时声明，但解释权在管理器：{@code CLOSE_TOP} 的"top"
     * 是全局栈顶，不是"声明者自己"，所以必须现取栈顶来读策略。
     */
    private void handleOutsideClick() {
        DefaultPopupHandle top = layerStack.peekAlive().orElse(null);
        if (top == null) return;

        switch (top.getOutsideClickAction()) {
            case NONE -> {
                // 不响应
            }
            case CLOSE_TOP -> closePopupImplicit(top, CloseReason.OUTSIDE_CLICK);
            case CLOSE_ALL -> {
                for (DefaultPopupHandle h : layerStack.aliveTopDown()) {
                    if (h.isClosed()) continue;
                    // 逐层独立判定：NONE / onDismiss 依旧受尊重；某层拒绝就停下
                    if (!closePopupImplicit(h, CloseReason.OUTSIDE_CLICK)) break;
                }
            }
        }
    }

    // ==================== 关闭 ====================

    @Override
    public void close(PopupHandle handle, boolean force) {
        requireFxApplicationThread();
        if (disposed) return;
        if (!(handle instanceof DefaultPopupHandle h)) {
            throw new IllegalArgumentException("Unsupported PopupHandle implementation: " + handle);
        }
        closePopupRecursive(h, CloseReason.EXPLICIT, force);
    }

    @Override
    public void closeTop() {
        requireFxApplicationThread();
        if (disposed) return;
        layerStack.peekAlive().ifPresent(h -> closePopupRecursive(h, CloseReason.EXPLICIT, false));
    }

    @Override
    public void closeAll(boolean force) {
        requireFxApplicationThread();
        if (disposed) return;
        for (DefaultPopupHandle h : layerStack.aliveTopDown()) {
            if (h.isClosed()) continue;
            closePopupRecursive(h, CloseReason.EXPLICIT, force);
        }
    }

    private boolean closePopupImplicit(DefaultPopupHandle handle, CloseReason reason) {
        return closePopupRecursive(handle, reason, false);
    }

    /**
     * @return 是否成功关闭（含"本来就已是关闭状态"）
     */
    private boolean closePopupRecursive(DefaultPopupHandle handle,
                                        CloseReason reason,
                                        boolean forceClose) {
        if (handle == null || handle.isClosed()) return true;

        if (!forceClose) {
            if (isDismissProtected(handle)) return false;
            DismissDecision d = askOnDismiss(handle, reason);
            if (!d.isAllowed()) return false;
            if (d.blocksAncestors()) {
                // 本次关闭请求整体不成立：连祖先也不尝试
                return false;
            }
        }

        // 先关子树：任一子层拒绝，整棵都不动，保持父子一致性
        for (DefaultPopupHandle child : new ArrayList<>(handle.getChildren())) {
            if (!closePopupRecursive(child, CloseReason.PARENT_CLOSED, forceClose)) {
                return false;
            }
        }
        processHandleClose(handle);
        return true;
    }

    private void processHandleClose(DefaultPopupHandle handle) {
        if (handle.isClosed()) return;

        // 1) 逻辑死亡：跑 closeHooks（解绑监听等，必须早于窗口 hide）
        handle.close();

        // 2) 摘树 + 出栈 + 停止焦点跟踪
        handle.getParent().ifPresent(p -> p.removeChild(handle));
        windowFocusTracker.untrack(handle.getPopup().hostWindow().orElse(null));
        layerStack.remove(handle);

        // 3) 视觉收尾：动画 → hide + exitHooks
        Animation anim = resolveAnimation(
                handle.exitAnimationStrategy(), defaultExitStrategy, handle);
        if (Utils.isZeroDuration(anim)) {
            // 无动画走同步快路径：保证 close → exit 在同一调用栈完成
            finishPopupHandle(handle);
            restoreFocusAfterDismissed(handle);
            return;
        }
        exitHandleOnAnimationFinished(anim, handle);
        try {
            anim.play();
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "exit animation failed for " + handle, ex);
            finishPopupHandle(handle);
            restoreFocusAfterDismissed(handle);
        }
    }

    private void exitHandleOnAnimationFinished(Animation anim, DefaultPopupHandle handle) {
        EventHandler<ActionEvent> userFinished = anim.getOnFinished();
        anim.setOnFinished(e -> {
            if (userFinished != null) runQuietly(() -> userFinished.handle(e));
            finishPopupHandle(handle);
            restoreFocusAfterDismissed(handle);
        });
    }

    /**
     * 真正隐藏窗口 + 跑 exitHooks。可重入安全（close 已置位）。
     */
    private void finishPopupHandle(DefaultPopupHandle handle) {
        boolean prev = hidingSelf;
        hidingSelf = true;
        try {
            runQuietly(() -> handle.getPopup().hide());
        } finally {
            hidingSelf = prev;
        }
        handle.invokeOnExitHooks();
    }

    // ==================== 焦点恢复 ====================

    private void restoreFocusAfterDismissed(DefaultPopupHandle dismissed) {
        if (!restoreFocusAfterDismissed || disposed) return;
        DefaultPopupHandle top = layerStack.peekAlive().orElse(null);
        if (top == null) return;

        runQuietly(() -> top.getPopup().toFront(this));

        // 焦点落回宿主窗口 —— Node 形态同样有效
        top.getPopup().hostWindow().ifPresent(w -> runQuietly(w::requestFocus));

        // 被关的是 top 的后代时，进一步把焦点落到 top 的锚点节点
        for (DefaultPopupHandle p = dismissed.getParent().orElse(null);
             p != null; p = p.getParent().orElse(null)) {
            if (p == top) {
                top.getAnchorNode().ifPresent(n -> {
                    if (!n.isDisabled() && n.isFocusTraversable()) n.requestFocus();
                });
                break;
            }
        }
    }

    // ==================== 策略判定 ====================

    private boolean isDismissProtected(DefaultPopupHandle handle) {
        for (DefaultPopupHandle p = handle; p != null; p = p.getParent().orElse(null)) {
            if (p.getDismissPolicy() == DismissPolicy.NONE) return true;
        }
        return false;
    }

    private DismissDecision askOnDismiss(DefaultPopupHandle handle, CloseReason reason) {
        return invokeOnDismiss(handle.getOnDismiss(), handle, reason);
    }

    private DismissDecision invokeOnDismiss(OnDismiss cb, PopupHandle handle, CloseReason reason) {
        if (cb == null) return DismissDecision.allow();
        try {
            DismissDecision d = cb.onDismiss(handle, reason);
            return (d == null) ? DismissDecision.allow() : d;
        } catch (RuntimeException ex) {
            // 保守：判定器出错时宁可不关，也不丢用户数据
            LOG.log(Level.SEVERE, "onDismiss threw; treating as veto. reason=" + reason, ex);
            return DismissDecision.veto();
        }
    }

    // ==================== 生命周期 ====================

    @Override
    public void dispose() {
        if (Platform.isFxApplicationThread()) {
            disposeOnFxThread();
            return;
        }
        // 非 FX 线程：切过去并同步等待，返回时保证全部窗口已 hide
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                disposeOnFxThread();
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOG.log(Level.WARNING, "dispose interrupted", ex);
        }
    }

    private void disposeOnFxThread() {
        if (disposed) return;
        disposed = true;

        // 先摘 owner 点击 filter：关闭过程会 hide 窗口，别让它再触发判定
        removeOwnerClickFilter();

        List<DefaultPopupHandle> targets = layerStack.aliveTopDown();
        layerStack.clear();                 // 先清空栈：避免关闭过程中 peekAlive 拿到将死句柄
        for (DefaultPopupHandle h : targets) {
            if (!h.isClosed()) processHandleClose(h);   // 强制：绕过 NONE 与 onDismiss
        }
        windowFocusTracker.dispose();
    }

    private void requireAlive() {
        if (disposed) throw new IllegalStateException("PopupManager already disposed");
    }

    private void checkOwnerAlive() {
        if (disposed) return;
        if (ownerRef.get() != null) return;
        dispose();
        throw new IllegalStateException("owner window is already garbage collected");
    }

    private static void requireFxApplicationThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("PopupManager must be called on FX Application Thread, "
                    + "was on " + Thread.currentThread().getName());
        }
    }

    private static void runQuietly(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "callback failed", ex);
        }
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public Optional<Window> getOwner() {
        return Optional.ofNullable(ownerRef.get());
    }


    @Override
    public Optional<Window> getTopWindow() {
        DefaultPopupHandle top = layerStack.peekAlive().orElse(null);
        return top == null ? Optional.empty() : top.getPopup().hostWindow();
    }

    @Override
    public Optional<PopupHandle> getTopHandle() {
        return Optional.ofNullable(layerStack.peekAlive().orElse(null));
    }


    @Override
    public boolean isValid() {
        return !disposed && ownerRef.get() != null;
    }

    // ==================== Builder ====================

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Window owner;
        private boolean restoreFocusAfterDismissed = true;
        private AnimationStrategy enterAnimation = Utils.noAnimationStrategy();
        private AnimationStrategy exitAnimation = Utils.noAnimationStrategy();

        public Builder owner(Window o) {
            this.owner = o;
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

        public Builder restoreFocusAfterDismissed(boolean b) {
            this.restoreFocusAfterDismissed = b;
            return this;
        }

        public DefaultPopupManager build() {
            Objects.requireNonNull(owner, "owner");
            AnimationStrategy enter = (enterAnimation != null) ? enterAnimation : Utils.noAnimationStrategy();
            AnimationStrategy exit = (exitAnimation != null) ? exitAnimation : Utils.noAnimationStrategy();
            return new DefaultPopupManager(owner, enter, exit, restoreFocusAfterDismissed);
        }
    }
}