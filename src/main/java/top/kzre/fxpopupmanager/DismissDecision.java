package top.kzre.fxpopupmanager;

/**
 * {@link OnDismiss} 的裁定结果。
 */
public final class DismissDecision {

    private static final DismissDecision ALLOW = new DismissDecision(true, false);
    private static final DismissDecision VETO  = new DismissDecision(false, false);

    private final boolean allowed;
    private final boolean blocksAncestors;

    private DismissDecision(boolean allowed, boolean blocksAncestors) {
        this.allowed = allowed;
        this.blocksAncestors = blocksAncestors;
    }

    /** 允许关闭当前浮层。 */
    public static DismissDecision allow() { return ALLOW; }

    /** 否决：当前浮层不关。祖先链是否继续由调用方决定（默认会继续尝试）。 */
    public static DismissDecision veto() { return VETO; }

    public boolean isAllowed() { return allowed; }

    /**
     * 否决并<b>阻断</b>祖先链：调用方在遍历到祖先帧时也应判失败。
     * 用于"这次关闭请求整体不成立"的语义（例如表单未保存，连父层一起不许关）。
     */
    public static DismissDecision vetoChain() { return new DismissDecision(false, true); }

    /** 为 true 时，祖先层的递归也应被中止。 */
    public boolean blocksAncestors() { return blocksAncestors; }
}