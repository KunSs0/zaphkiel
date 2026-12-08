package ink.ptms.zaphkiel.impl.item

import ink.ptms.zaphkiel.api.Item
import ink.ptms.zaphkiel.api.ItemCluster
import org.bukkit.inventory.ItemStack

/**
 * 业务物品簇配置校验与嵌套展开器。
 *
 * 负责在加载期对原始簇定义执行非空校验、物品存在性校验、直接成员去重、
 * 子簇存在性校验与环检测，并按「直接 items 优先、随后依次展开子簇」生成有序成员列表。
 */
object ItemClusterResolver {

    /**
     * 校验并展开全部原始物品簇定义。
     *
     * @param definitions 全部原始簇定义映射（键为簇 ID）。
     * @param knownItemIds 当前已加载的全部 Zaphkiel 物品 ID 集合。
     * @param itemLookup 运行期物品实例查找器。
     * @param itemIdReader 运行期物品栈 ID 读取器。
     * @return 按输入顺序生成的已展开 [ItemCluster] 列表。
     * @throws IllegalStateException 任一校验失败或检测到嵌套环时抛出。
     */
    fun resolveAll(
        definitions: Map<String, RawItemClusterDefinition>,
        knownItemIds: Set<String>,
        itemLookup: (String) -> Item?,
        itemIdReader: (ItemStack) -> String?
    ): List<ItemCluster> {
        for (definition in definitions.values) {
            validateDefinition(definition, definitions, knownItemIds)
        }
        val expandedCache = LinkedHashMap<String, List<String>>()
        val visiting = LinkedHashSet<String>()
        val result = ArrayList<ItemCluster>(definitions.size)
        for (definition in definitions.values) {
            val orderedIds = expandCluster(definition.id, definitions, visiting, expandedCache)
            if (orderedIds.isEmpty()) {
                throw IllegalStateException("Item cluster '${definition.id}' resolved to empty items.")
            }
            result.add(DefaultItemCluster(definition.id, definition.displayName, orderedIds, itemLookup, itemIdReader))
        }
        return result
    }

    /**
     * 校验单个原始簇定义的字段合法性。
     *
     * @param definition 原始簇定义。
     * @param allDefinitions 全部簇定义映射。
     * @param knownItemIds 已知物品 ID 集合。
     */
    private fun validateDefinition(
        definition: RawItemClusterDefinition,
        allDefinitions: Map<String, RawItemClusterDefinition>,
        knownItemIds: Set<String>
    ) {
        if (definition.id.isBlank()) {
            throw IllegalStateException("Item cluster id cannot be blank.")
        }
        if (definition.displayName.isBlank()) {
            throw IllegalStateException("Item cluster '${definition.id}' display-name cannot be blank.")
        }
        if (definition.items.isEmpty() && definition.clusters.isEmpty()) {
            throw IllegalStateException("Item cluster '${definition.id}' must declare at least one item or child cluster.")
        }
        val seenItems = HashSet<String>()
        for (itemId in definition.items) {
            if (itemId.isBlank()) {
                throw IllegalStateException("Item cluster '${definition.id}' contains a blank item id.")
            }
            if (!seenItems.add(itemId)) {
                throw IllegalStateException("Item cluster '${definition.id}' contains duplicate item '$itemId'.")
            }
            if (!knownItemIds.contains(itemId)) {
                throw IllegalStateException("Item cluster '${definition.id}' references missing item '$itemId'.")
            }
        }
        val seenClusters = HashSet<String>()
        for (childClusterId in definition.clusters) {
            if (childClusterId.isBlank()) {
                throw IllegalStateException("Item cluster '${definition.id}' contains a blank child cluster id.")
            }
            if (!seenClusters.add(childClusterId)) {
                throw IllegalStateException("Item cluster '${definition.id}' contains duplicate child cluster '$childClusterId'.")
            }
            if (!allDefinitions.containsKey(childClusterId)) {
                throw IllegalStateException("Item cluster '${definition.id}' references missing child cluster '$childClusterId'.")
            }
        }
    }

    /**
     * 深度优先展开指定簇的有序物品 ID 列表并检测循环引用。
     *
     * @param clusterId 目标簇 ID。
     * @param definitions 全部原始簇定义。
     * @param visiting 当前递归栈，用于环检测。
     * @param cache 已展开结果缓存。
     * @return 去重保序的物品 ID 列表。
     */
    private fun expandCluster(
        clusterId: String,
        definitions: Map<String, RawItemClusterDefinition>,
        visiting: MutableSet<String>,
        cache: MutableMap<String, List<String>>
    ): List<String> {
        val cached = cache[clusterId]
        if (cached != null) {
            return cached
        }
        if (!visiting.add(clusterId)) {
            throw IllegalStateException("Item cluster cycle detected at '$clusterId'.")
        }
        val definition = definitions[clusterId]
        if (definition == null) {
            throw IllegalStateException("Item cluster '$clusterId' is missing during expansion.")
        }
        val merged = LinkedHashSet<String>()
        for (itemId in definition.items) {
            merged.add(itemId)
        }
        for (childId in definition.clusters) {
            val childItems = expandCluster(childId, definitions, visiting, cache)
            for (childItemId in childItems) {
                merged.add(childItemId)
            }
        }
        visiting.remove(clusterId)
        val ordered = ArrayList<String>(merged.size)
        for (itemId in merged) {
            ordered.add(itemId)
        }
        cache[clusterId] = ordered
        return ordered
    }
}
