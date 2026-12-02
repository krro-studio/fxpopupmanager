package top.kzre.fxpopupmanager;

/** 点击父浮层内部时的行为。 */
public enum ParentClickAction {

    /** 收起该父层下的所有子浮层。 */
    CLOSE_DESCENDANTS,

    /** 不响应。 */
    NONE
}