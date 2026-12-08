package ink.ptms.zaphkiel.impl.item

import ink.ptms.zaphkiel.Zaphkiel
import ink.ptms.zaphkiel.api.Item
import ink.ptms.zaphkiel.api.ItemCluster
import org.bukkit.inventory.ItemStack
import java.util.Collections

/**
 * 默认业务物品簇实现。
 *
 * @property id 物品簇全局唯一 ID。
 * @property displayName 展示名称。
 * @param orderedItemIds 已展开并去重保序的物品 ID 列表。
 * @param itemLookup 按物品 ID 查找已注册 [Item] 的解析器。
 * @param itemIdReader 从 [ItemStack] 读取 Zaphkiel 物品 ID 的读取器。
 */
class DefaultItemCluster(
    override val id: String,
    override val displayName: String,
    orderedItemIds: List<String>,
    private val itemLookup: (String) -> Item? = { itemId -> Zaphkiel.api().getItemManager().getItem(itemId) },
    private val itemIdReader: (ItemStack) -> String? = { itemStack -> Zaphkiel.api().getItemHandler().getItemId(itemStack) }
) : ItemCluster {

    override val itemIds: List<String>

    private val priorityIndex: Map<String, Int>

    init {
        val copied = ArrayList<String>(orderedItemIds.size)
        val indexMap = LinkedHashMap<String, Int>(orderedItemIds.size)
        for (index in orderedItemIds.indices) {
            val itemId = orderedItemIds[index]
            if (indexMap.containsKey(itemId)) {
                throw IllegalArgumentException("Duplicate item '$itemId' in item cluster '$id'.")
            }
            copied.add(itemId)
            indexMap[itemId] = index
        }
        itemIds = Collections.unmodifiableList(copied)
        priorityIndex = indexMap
    }

    override fun getItems(): List<Item> {
        val result = ArrayList<Item>(itemIds.size)
        for (itemId in itemIds) {
            val item = itemLookup(itemId)
            if (item != null) {
                result.add(item)
            }
        }
        return result
    }

    override fun contains(itemId: String): Boolean {
        return priorityIndex.containsKey(itemId)
    }

    override fun matches(itemStack: ItemStack?): Boolean {
        if (itemStack == null || itemStack.type.isAir) {
            return false
        }
        val actualId = itemIdReader(itemStack)
        if (actualId == null) {
            return false
        }
        return contains(actualId)
    }

    override fun priorityOf(itemId: String): Int {
        val index = priorityIndex[itemId]
        if (index == null) {
            return -1
        }
        return index
    }
}
