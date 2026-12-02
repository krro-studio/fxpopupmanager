package top.kzre.fxpopupmanager.impl;

import javafx.util.Duration;

/**
 * 一条 Toast 的<b>描述</b>（不可变）。只说"要说什么、留多久、多重要"——
 * 不含节点、不含任何调度状态，所以可以被队列持有、被去重比较。
 */
public final class ToastSpec {

    /** 短提示，3s。 */
    public static final Duration SHORT = Duration.seconds(3);
    /** 长提示，6s。 */
    public static final Duration LONG = Duration.seconds(6);
    /**
     * 常驻，不自动关。
     *
     * <p>用极大毫秒值表达"自动关闭计时永远不会到点"。
     * <b>不要</b>用 {@code Animation.INDEFINITE} —— 那是 {@code int} 且语义是
     * "循环次数无限"，与时长无关。
     */
    public static final Duration INDEFINITE = Duration.millis(Long.MAX_VALUE);

    public enum Severity { INFO, SUCCESS, WARNING, ERROR }

    private final String title;
    private final String message;
    private final Severity severity;
    private final Duration duration;
    private final String actionLabel;
    private final Runnable onAction;
    private final boolean closeOnAction;
    private final boolean dismissible;
    private final Object key;

    private ToastSpec(Builder b) {
        this.title = b.title;
        this.message = b.message;
        this.severity = b.severity;
        this.duration = b.duration;
        this.actionLabel = b.actionLabel;
        this.onAction = b.onAction;
        this.closeOnAction = b.closeOnAction;
        this.dismissible = b.dismissible;
        this.key = b.key;
    }

    public static Builder message(String message) {
        return new Builder().message(message);
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Severity getSeverity() { return severity; }
    public Duration getDuration() { return duration; }
    public String getActionLabel() { return actionLabel; }
    public Runnable getOnAction() { return onAction; }
    public boolean isCloseOnAction() { return closeOnAction; }
    public boolean isDismissible() { return dismissible; }
    public Object getKey() { return key; }

    public boolean hasAction() {
        return actionLabel != null && onAction != null;
    }

    /** 是否常驻。用哨兵值比较，不调 Duration.isIndefinite()（那是循环次数语义）。 */
    public boolean isIndefinite() {
        return duration == null || duration == INDEFINITE;
    }

    @Override
    public String toString() {
        return "ToastSpec{title=" + title + ", message=" + message
                + ", severity=" + severity + ", key=" + key + '}';
    }

    public static final class Builder {

        private String title;
        private String message;
        private Severity severity = Severity.INFO;
        private Duration duration = SHORT;
        private String actionLabel;
        private Runnable onAction;
        private boolean closeOnAction = true;
        private boolean dismissible = true;
        private Object key;

        public Builder title(String v) { this.title = v; return this; }
        public Builder message(String v) { this.message = v; return this; }
        public Builder severity(Severity v) { this.severity = v; return this; }
        public Builder duration(Duration v) { this.duration = v; return this; }
        public Builder indefinite() { this.duration = INDEFINITE; return this; }

        public Builder action(String label, Runnable run) {
            this.actionLabel = label;
            this.onAction = run;
            return this;
        }

        public Builder closeOnAction(boolean v) { this.closeOnAction = v; return this; }
        public Builder dismissible(boolean v) { this.dismissible = v; return this; }

        /** 去重键：同 key 已在显示时替换该条，而不是叠一条新的。 */
        public Builder key(Object v) { this.key = v; return this; }

        public ToastSpec build() {
            if (title == null && message == null) {
                throw new IllegalArgumentException("title 与 message 不能同时为空");
            }
            return new ToastSpec(this);
        }
    }
}