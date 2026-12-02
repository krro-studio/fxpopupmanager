package top.kzre.fxpopupmanager;

/**
 * 关闭拦截器：用户在关闭前的最后裁定权。
 *
 * <p>抛异常按否决处理（保守策略：宁可不关，也不丢数据）。
 */
@FunctionalInterface
public interface OnDismiss {

    DismissDecision onDismiss(PopupHandle handle, CloseReason reason);
}