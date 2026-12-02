package top.kzre.fxpopupmanager;

import javafx.scene.Node;

/**
 * 交互根节点的挂载/摘除回调对。实现须保证成对调用。
 */
@FunctionalInterface
public interface RootAttachment {

    /** 根节点已就绪（含被替换后的新根），在此挂监听。 */
    void onAttach(Node root);

    /** 根节点即将失效（含被替换前的旧根），在此摘监听。 */
    default void onDetach(Node root) { }
}