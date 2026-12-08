package ink.ptms.zaphkiel.api

import ink.ptms.zaphkiel.item.meta.Meta
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * Zaphkiel
 * ink.ptms.zaphkiel.api.ItemManager
 *
 * @author 坏黑
 * @since 2022/7/20 02:15
 */
interface ItemManager {

    /**
     * 发放物品
     */
    fun giveItem(player: Player, item: Item, amount: Int = 1): Boolean

    /**
     * 发放物品
     */
    fun giveItem(player: Player, name: String, amount: Int = 1): Boolean

    /**
     * 获取物品
     */
    fun getItem(name: String): Item?

    /**
     * 获取所有物品
     */
    fun getItemMap(): Map<String, Item>

    /**
     * 获取模型
     */
    fun getModel(name: String): Model?

    /**
     * 获取所有模型
     */
    fun getModelMap(): Map<String, Model>

    /**
     * 获取展示方案
     */
    fun getDisplay(name: String): Display?

    /**
     * 获取所有展示方案
     */
    fun getDisplayMap(): Map<String, Display>

    /**
     * 获取分组
     */
    fun getGroup(name: String): Group?

    /**
     * 获取所有分组
     */
    fun getGroupMap(): Map<String, Group>

    /**
     * 获取元数据
     */
    fun getMeta(name: String): Class<out Meta>?

    /**
     * 获取所有元数据类
     */
    fun getMetaMap(): Map<String, Class<out Meta>>

    /**
     * 注册新的物品
     */
    fun registerItem(item: Item)

    /**
     * 注销物品
     */
    fun unregisterItem(item: Item)

    /**
     * 注册新的模型
     */
    fun registerModel(model: Model)

    /**
     * 注销模型
     */
    fun unregisterModel(model: Model)

    /**
     * 注册新的展示方案
     */
    fun registerDisplay(display: Display)

    /**
     * 注销展示方案
     */
    fun unregisterDisplay(display: Display)

    /**
     * 注册新的分组
     */
    fun registerGroup(group: Group)

    /**
     * 注销分组
     */
    fun unregisterGroup(group: Group)

    /**
     * 注册新的元数据类
     */
    fun registerMeta(meta: Class<out Meta>)

    /**
     * 注销元数据类
     */
    fun unregisterMeta(meta: Class<out Meta>)

    /**
     * 生成新的物品流
     */
    fun generateItem(id: String, player: Player? = null): ItemStream?

    /**
     * 生成新的物品流并构建成 ItemStack
     */
    fun generateItemStack(id: String, player: Player? = null): ItemStack?

    /**
     * 按 ID 查询业务物品簇。
     *
     * @param id 物品簇 ID。
     * @return 对应的物品簇，不存在时返回 null。
     */
    fun getCluster(id: String): ItemCluster?

    /**
     * 获取全部已注册业务物品簇映射。
     *
     * @return 物品簇只读映射。
     */
    fun getClusterMap(): Map<String, ItemCluster>

    /**
     * 反查指定物品 ID 所属的全部业务物品簇。
     *
     * @param itemId Zaphkiel 物品 ID。
     * @return 所属物品簇列表。
     */
    fun getClustersByItem(itemId: String): List<ItemCluster>

    /**
     * 注册业务物品簇。
     *
     * @param cluster 待注册的物品簇。
     */
    fun registerCluster(cluster: ItemCluster)

    /**
     * 注销业务物品簇。
     *
     * @param cluster 待注销的物品簇。
     */
    fun unregisterCluster(cluster: ItemCluster)

    /**
     * 统计玩家背包中命中指定物品簇的物品总数量。
     *
     * @param player 玩家。
     * @param id 物品簇 ID。
     * @return 命中物品总数量；簇不存在时返回 0。
     */
    fun countCluster(player: Player, id: String): Int

    /**
     * 按物品簇优先级顺序统计玩家背包中各成员物品的持有数量。
     *
     * @param player 玩家。
     * @param id 物品簇 ID。
     * @return 按簇内顺序排列的物品 ID 到持有数量映射；簇不存在时返回空映射。
     */
    fun countClusterByMember(player: Player, id: String): Map<String, Int>

    /**
     * 按物品簇优先级顺序从玩家背包原子扣除指定总数量。
     *
     * 先整体核验背包总量足够再执行扣减，避免总量不足时半扣；
     * 返回实际扣除的物品 ID 到扣除数量有序映射，总量不足或簇不存在时返回空映射。
     *
     * @param player 玩家。
     * @param id 物品簇 ID。
     * @param amount 需要扣除的总数量。
     * @return 实际扣除明细映射。
     */
    fun takeCluster(player: Player, id: String, amount: Int): Map<String, Int>
}