package top.kzre.fxpopupmanager;

/**
 * 浮层自身"能否被外部事件关闭"的策略 —— 与其他枚举
 * （外部事件怎么作用）是正交的两个维度。
 * <br>
 *浮层对"外部事件"的响应策略。粗粒度总闸，细粒度交给 {@link OnDismiss}。
 *
 * <table border="1">
 *   <caption>区别</caption>
 *   <tr><th></th><th>PopupPolicy</th><th>DismissPolicy</th></tr>
 *   <tr><td>回答的问题</td><td>点击外侧 / 失焦时，这个浮层<b>要不要</b>被关</td>
 *       <td>这个浮层<b>允不允许</b>被外部事件关</td></tr>
 *   <tr><td>典型场景</td><td>CLOSE_TOP vs CLOSE_ALL 的粒度选择</td>
 *       <td>引导遮罩 / 模态框这类"只能由业务代码关闭"的浮层</td></tr>
 *   <tr><td>显式 hide() 是否绕过</td><td>不绕过（policy 决定是否响应）</td>
 *       <td>绕过</td></tr>
 * </table>
 *
 * <p>NONE 具有<b>向上保护</b>语义：父层为 NONE 时，其所有子层同样不会被外部事件关闭。
 */
public enum DismissPolicy {

    /** 响应外部事件（Esc / 外部点击 / 失焦），是否真关由 OnDismiss 再裁定。 */
    AUTO,

    /** 不响应任何外部事件。仅显式 {@code close} 或祖先关闭能关掉它。 */
    NONE
}