package ink.ptms.zaphkiel.impl.item

import ink.ptms.zaphkiel.api.ItemCluster

/**
 * 物品簇库存统计与按优先级原子扣减核心逻辑。
 *
 * 将背包扫描、按成员统计、总量核验与按序扣减抽象为无 Bukkit 运行时依赖的纯函数，
 * 便于生产调用与纯 JVM 单元测试共用同一套规则。
 */
object ItemClusterInventoryOps {

    /**
     * 按物品簇声明优先级统计各成员持有量。
     *
     * @param cluster 目标物品簇。
     * @param countsByItemId 玩家库存中各物品 ID 的持有量映射。
     * @return 按簇内成员顺序排列的物品 ID 到持有量映射（缺省成员为 0）。
     */
    fun countByMember(cluster: ItemCluster, countsByItemId: Map<String, Int>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>(cluster.itemIds.size)
        for (itemId in cluster.itemIds) {
            val count = countsByItemId[itemId]
            if (count == null || count < 0) {
                result[itemId] = 0
            } else {
                result[itemId] = count
            }
        }
        return result
    }

    /**
     * 计算物品簇总持有量。
     *
     * @param cluster 目标物品簇。
     * @param countsByItemId 玩家库存中各物品 ID 的持有量映射。
     * @return 簇内全部成员持有量之和。
     */
    fun countTotal(cluster: ItemCluster, countsByItemId: Map<String, Int>): Int {
        var total = 0
        for (itemId in cluster.itemIds) {
            val count = countsByItemId[itemId]
            if (count != null && count > 0) {
                total = Math.addExact(total, count)
            }
        }
        return total
    }

    /**
     * 按物品簇优先级规划各成员扣除数量；总量不足时返回空映射以保证零半扣。
     *
     * @param cluster 目标物品簇。
     * @param countsByItemId 玩家库存中各物品 ID 的持有量映射。
     * @param amount 需要扣除的总数量。
     * @return 按优先级顺序排列的 `itemId -> 计划扣除数量`（仅包含 > 0 的条目）；不足时为空映射。
     */
    fun planTake(cluster: ItemCluster, countsByItemId: Map<String, Int>, amount: Int): Map<String, Int> {
        if (amount <= 0) {
            return emptyMap()
        }
        val memberCounts = countByMember(cluster, countsByItemId)
        val total = countTotal(cluster, memberCounts)
        if (total < amount) {
            return emptyMap()
        }
        var remaining = amount
        val plan = LinkedHashMap<String, Int>()
        for (itemId in cluster.itemIds) {
            if (remaining <= 0) {
                break
            }
            val available = memberCounts[itemId] ?: 0
            if (available <= 0) {
                continue
            }
            val takeAmount = minOf(remaining, available)
            plan[itemId] = takeAmount
            remaining -= takeAmount
        }
        if (remaining > 0) {
            return emptyMap()
        }
        return plan
    }

    /**
     * 按优先级执行物品簇扣减，任一成员扣减失败时立即按逆序回滚此前已扣除成员。
     *
     * @param cluster 目标物品簇。
     * @param countsByItemId 当前库存统计。
     * @param amount 需要扣除的总数量。
     * @param taker 执行单个成员扣减的函数，成功返回 true。
     * @param restorer 失败回滚时返还单个成员的函数。
     * @return 全部扣除成功时返回实际扣除的 `itemId -> 扣除数量` 有序映射；失败或不足时返回空映射。
     */
    fun executeTake(
        cluster: ItemCluster,
        countsByItemId: Map<String, Int>,
        amount: Int,
        taker: (String, Int) -> Boolean,
        restorer: (String, Int) -> Unit
    ): Map<String, Int> {
        val plan = planTake(cluster, countsByItemId, amount)
        if (plan.isEmpty()) {
            return emptyMap()
        }
        val deducted = ArrayList<Pair<String, Int>>(plan.size)
        for (entry in plan.entries) {
            val itemId = entry.key
            val takeAmount = entry.value
            val success = taker(itemId, takeAmount)
            if (!success) {
                var index = deducted.size - 1
                while (index >= 0) {
                    val rollbackEntry = deducted[index]
                    restorer(rollbackEntry.first, rollbackEntry.second)
                    index -= 1
                }
                return emptyMap()
            }
            deducted.add(Pair(itemId, takeAmount))
        }
        val result = LinkedHashMap<String, Int>(deducted.size)
        for (entry in deducted) {
            result[entry.first] = entry.second
        }
        return result
    }
}
