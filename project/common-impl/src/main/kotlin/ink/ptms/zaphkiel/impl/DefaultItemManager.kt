package ink.ptms.zaphkiel.impl

import ink.ptms.zaphkiel.Zaphkiel
import ink.ptms.zaphkiel.api.*
import ink.ptms.zaphkiel.api.event.ItemGiveEvent
import ink.ptms.zaphkiel.impl.item.ItemClusterInventoryOps
import ink.ptms.zaphkiel.impl.meta.MetaKey
import ink.ptms.zaphkiel.item.meta.Meta
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import taboolib.common.io.runningClassMapInJar
import taboolib.platform.util.giveItem
import java.util.Collections

/**
 * Zaphkiel
 * ink.ptms.zaphkiel.impl.DefaultItemManager
 *
 * @author 坏黑
 * @since 2022/7/23 16:15
 */
class DefaultItemManager : ItemManager {

    val registeredItem = HashMap<String, Item>()

    val registeredModel = HashMap<String, Model>()

    val registeredDisplay = HashMap<String, Display>()

    val registeredGroup = HashMap<String, Group>()

    val registeredCluster = LinkedHashMap<String, ItemCluster>()

    val clustersByItem = HashMap<String, MutableList<ItemCluster>>()

    @Suppress("UNCHECKED_CAST")
    val registeredMeta: MutableMap<String, Class<out Meta>> = runningClassMapInJar
        .values
        .filter { it.hasAnnotation(MetaKey::class.java) }
        .associateBy { c -> c.getAnnotation(MetaKey::class.java).property("value", "") }
        .mapValues { it.value.toClass() as Class<out Meta> }
        .toMutableMap()

    fun clearItem() {
        registeredItem.clear()
        registeredModel.clear()
        registeredGroup.clear()
        clearCluster()
    }

    /**
     * 清理全部业务物品簇及其反向索引。
     */
    fun clearCluster() {
        registeredCluster.clear()
        clustersByItem.clear()
    }

    fun clearDisplay() {
        registeredDisplay.clear()
    }

    override fun giveItem(player: Player, item: Item, amount: Int): Boolean {
        val event = ItemGiveEvent(player, item.build(player), amount).also { it.call() }
        if (!event.isCancelled) {
            val itemStack = event.itemStream.rebuildToItemStack(player)
            // 物品最大堆叠数量
            val maxStackSize = itemStack.maxStackSize
            // 计算需要发送的次数
            val times = event.amount / maxStackSize
            val remainder = event.amount % maxStackSize
            // 发送整数倍的最大堆叠数量
            repeat(times) {
                player.giveItem(itemStack.clone().also { it.amount = maxStackSize })
            }
            // 发送剩余数量
            if (remainder > 0) {
                player.giveItem(itemStack.clone().also { it.amount = remainder })
            }
            return true
        }
        return false
    }

    override fun giveItem(player: Player, name: String, amount: Int): Boolean {
        return giveItem(player, getItem(name) ?: return false, amount)
    }

    override fun getItem(name: String): Item? {
        return registeredItem[name]
    }

    override fun getItemMap(): Map<String, Item> {
        return registeredItem
    }

    override fun getModel(name: String): Model? {
        return registeredModel[name]
    }

    override fun getModelMap(): Map<String, Model> {
        return registeredModel
    }

    override fun getDisplay(name: String): Display? {
        return registeredDisplay[name]
    }

    override fun getDisplayMap(): Map<String, Display> {
        return registeredDisplay
    }

    override fun getGroup(name: String): Group? {
        return registeredGroup[name]
    }

    override fun getGroupMap(): Map<String, Group> {
        return registeredGroup
    }

    override fun getMeta(name: String): Class<out Meta>? {
        return registeredMeta[name]
    }

    override fun getMetaMap(): Map<String, Class<out Meta>> {
        return registeredMeta
    }

    override fun registerItem(item: Item) {
        registeredItem[item.id] = item
    }

    override fun unregisterItem(item: Item) {
        registeredItem.remove(item.id)
    }

    override fun registerModel(model: Model) {
        registeredModel[model.id] = model
    }

    override fun unregisterModel(model: Model) {
        registeredModel.remove(model.id)
    }

    override fun registerDisplay(display: Display) {
        registeredDisplay[display.id] = display
    }

    override fun unregisterDisplay(display: Display) {
        registeredDisplay.remove(display.id)
    }

    override fun registerGroup(group: Group) {
        registeredGroup[group.name] = group
    }

    override fun unregisterGroup(group: Group) {
        registeredGroup.remove(group.name)
    }

    override fun registerMeta(meta: Class<out Meta>) {
        registeredMeta[meta.getAnnotation(MetaKey::class.java).value] = meta
    }

    override fun unregisterMeta(meta: Class<out Meta>) {
        registeredMeta.remove(meta.getAnnotation(MetaKey::class.java).value)
    }

    override fun generateItem(id: String, player: Player?): ItemStream? {
        return registeredItem[id]?.build(player)
    }

    override fun generateItemStack(id: String, player: Player?): ItemStack? {
        return registeredItem[id]?.build(player)?.toItemStack(player)
    }

    override fun getCluster(id: String): ItemCluster? {
        return registeredCluster[id]
    }

    override fun getClusterMap(): Map<String, ItemCluster> {
        return Collections.unmodifiableMap(registeredCluster)
    }

    override fun getClustersByItem(itemId: String): List<ItemCluster> {
        val list = clustersByItem[itemId]
        if (list == null) {
            return emptyList()
        }
        return Collections.unmodifiableList(ArrayList(list))
    }

    override fun registerCluster(cluster: ItemCluster) {
        val previous = registeredCluster[cluster.id]
        if (previous != null) {
            unregisterCluster(previous)
        }
        registeredCluster[cluster.id] = cluster
        for (itemId in cluster.itemIds) {
            var bucket = clustersByItem[itemId]
            if (bucket == null) {
                bucket = ArrayList()
                clustersByItem[itemId] = bucket
            }
            bucket.add(cluster)
        }
    }

    override fun unregisterCluster(cluster: ItemCluster) {
        val removed = registeredCluster.remove(cluster.id)
        if (removed == null) {
            return
        }
        for (itemId in removed.itemIds) {
            val bucket = clustersByItem[itemId]
            if (bucket == null) {
                continue
            }
            bucket.remove(removed)
            if (bucket.isEmpty()) {
                clustersByItem.remove(itemId)
            }
        }
    }

    override fun countCluster(player: Player, id: String): Int {
        val cluster = registeredCluster[id]
        if (cluster == null) {
            return 0
        }
        val counts = scanPlayerItemCounts(player, cluster)
        return ItemClusterInventoryOps.countTotal(cluster, counts)
    }

    override fun countClusterByMember(player: Player, id: String): Map<String, Int> {
        val cluster = registeredCluster[id]
        if (cluster == null) {
            return emptyMap()
        }
        val counts = scanPlayerItemCounts(player, cluster)
        return ItemClusterInventoryOps.countByMember(cluster, counts)
    }

    override fun takeCluster(player: Player, id: String, amount: Int): Map<String, Int> {
        val cluster = registeredCluster[id]
        if (cluster == null || amount <= 0) {
            return emptyMap()
        }
        val counts = scanPlayerItemCounts(player, cluster)
        return ItemClusterInventoryOps.executeTake(
            cluster = cluster,
            countsByItemId = counts,
            amount = amount,
            taker = { itemId, takeAmount ->
                val item = registeredItem[itemId]
                if (item == null) {
                    false
                } else {
                    item.takeItem(player, takeAmount)
                }
            },
            restorer = { itemId, restoreAmount ->
                val item = registeredItem[itemId]
                if (item != null) {
                    giveItem(player, item, restoreAmount)
                }
            }
        )
    }

    /**
     * 扫描玩家主背包存储槽位中属于目标物品簇的各成员物品持有量。
     *
     * @param player 玩家。
     * @param cluster 目标物品簇。
     * @return 成员物品 ID 到持有数量的映射。
     */
    private fun scanPlayerItemCounts(player: Player, cluster: ItemCluster): Map<String, Int> {
        val counts = HashMap<String, Int>()
        val handler = Zaphkiel.api().getItemHandler()
        val storage = player.inventory.storageContents
        for (itemStack in storage) {
            if (itemStack == null || itemStack.type.isAir) {
                continue
            }
            val itemId = handler.getItemId(itemStack)
            if (itemId == null || !cluster.contains(itemId)) {
                continue
            }
            val current = counts[itemId] ?: 0
            counts[itemId] = Math.addExact(current, itemStack.amount)
        }
        return counts
    }
}