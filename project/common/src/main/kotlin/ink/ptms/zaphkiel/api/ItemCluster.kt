package ink.ptms.zaphkiel.api

import org.bukkit.inventory.ItemStack

/**
 * Zaphkiel 业务物品簇。
 *
 * 区别于按目录结构生成的菜单展示分组 [Group]，物品簇用于将多个独立物品 ID 聚合为
 * 同一可互替业务集合，并按声明先后顺序定义默认消费优先级（索引越小越先扣除）。
 */
interface ItemCluster {

    /**
     * 物品簇全局唯一 ID。
     */
    val id: String

    /**
     * 物品簇展示名称。
     */
    val displayName: String

    /**
     * 已展开且去重保序的 Zaphkiel 物品 ID 列表（索引 0 优先级最高）。
     */
    val itemIds: List<String>

    /**
     * 按优先级顺序获取当前已注册的 Zaphkiel 物品实例列表。
     *
     * @return 有序物品列表。
     */
    fun getItems(): List<Item>

    /**
     * 判断指定物品 ID 是否属于当前物品簇。
     *
     * @param itemId Zaphkiel 物品 ID。
     * @return 属于当前簇时返回 true。
     */
    fun contains(itemId: String): Boolean

    /**
     * 判断 Bukkit 物品栈是否属于当前物品簇。
     *
     * @param itemStack 待检查的物品栈。
     * @return 命中当前簇任一成员时返回 true。
     */
    fun matches(itemStack: ItemStack?): Boolean

    /**
     * 查询指定物品 ID 在当前物品簇中的优先级索引。
     *
     * @param itemId Zaphkiel 物品 ID。
     * @return 0 起的优先级索引，不属于当前簇时返回 -1。
     */
    fun priorityOf(itemId: String): Int
}
