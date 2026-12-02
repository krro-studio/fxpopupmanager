package top.kzre.fxpopupmanager;

/** 点击浮层之外区域时的行为。 */
public enum OutsideClickAction {

    /** 关闭所有可被外部事件关闭的浮层。 */
    CLOSE_ALL,

    /** 只关闭最上层。 */
    CLOSE_TOP,

    /** 不响应。 */
    NONE
}