package com.yunke.ainote.ui.mindmap

/** 布局后的节点：坐标为内容坐标系（未施加平移 / 缩放）。 */
data class LayoutNode(
    val node: MindNode,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val depth: Int,
)

data class LayoutEdge(val from: LayoutNode, val to: LayoutNode)

data class MindLayout(
    val nodes: List<LayoutNode>,
    val edges: List<LayoutEdge>,
    val contentWidth: Float,
    val contentHeight: Float,
)

/**
 * 水平（根左子右）树布局：自底向上算子树高度，父节点在子树纵向居中；
 * 子节点按槽位自上而下堆叠，避免纵向重叠。
 */
object MindLayoutEngine {

    fun layout(
        root: MindNode,
        nodeWidth: (depth: Int) -> Float,
        nodeHeight: Float,
        hGap: Float,
        vGap: Float,
    ): MindLayout {
        val nodes = mutableListOf<LayoutNode>()
        val edges = mutableListOf<LayoutEdge>()

        fun subtreeHeight(node: MindNode, depth: Int): Float {
            if (node.children.isEmpty()) return nodeHeight
            val kids = node.children.sumOf { subtreeHeight(it, depth + 1).toDouble() }
            val gaps = vGap * (node.children.size - 1).coerceAtLeast(0)
            return (kids + gaps).toFloat().coerceAtLeast(nodeHeight)
        }

        fun place(node: MindNode, depth: Int, x: Float, topY: Float) {
            val w = nodeWidth(depth)
            val h = nodeHeight
            val subH = subtreeHeight(node, depth)
            val y = topY + (subH - h) / 2f
            val laid = LayoutNode(node, x, y, w, h, depth)
            nodes += laid

            var childTop = topY
            node.children.forEach { child ->
                val childSub = subtreeHeight(child, depth + 1)
                place(child, depth + 1, x + w + hGap, childTop)
                edges += LayoutEdge(laid, nodes.last())
                childTop += childSub + vGap
            }
        }

        place(root, 0, 0f, 0f)
        val contentWidth = nodes.maxOfOrNull { it.x + it.width } ?: 0f
        val contentHeight = nodes.maxOfOrNull { it.y + it.height } ?: 0f
        return MindLayout(nodes, edges, contentWidth, contentHeight)
    }
}
