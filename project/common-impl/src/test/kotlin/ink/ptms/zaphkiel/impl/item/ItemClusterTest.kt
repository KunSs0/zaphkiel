package ink.ptms.zaphkiel.impl.item

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 业务物品簇解析校验、嵌套展开与按优先级原子扣减单元测试。
 */
class ItemClusterTest {

    @Test
    fun `resolveAll preserves item order expands nested clusters and deduplicates`() {
        val definitions = LinkedHashMap<String, RawItemClusterDefinition>()
        definitions["iron_ingot"] = RawItemClusterDefinition(
            id = "iron_ingot",
            displayName = "铁锭",
            items = listOf("mat_iron_ingot", "mat_iron_ingot_high"),
            clusters = emptyList()
        )
        definitions["steel_ingot"] = RawItemClusterDefinition(
            id = "steel_ingot",
            displayName = "钢锭",
            items = listOf("mat_steel_ingot", "mat_iron_ingot_high"),
            clusters = emptyList()
        )
        definitions["any_metal"] = RawItemClusterDefinition(
            id = "any_metal",
            displayName = "任意金属锭",
            items = listOf("mat_copper_ingot"),
            clusters = listOf("iron_ingot", "steel_ingot")
        )
        val knownItems = setOf("mat_iron_ingot", "mat_iron_ingot_high", "mat_steel_ingot", "mat_copper_ingot")
        val resolved = ItemClusterResolver.resolveAll(
            definitions = definitions,
            knownItemIds = knownItems,
            itemLookup = { null },
            itemIdReader = { null }
        )
        assertEquals(3, resolved.size)
        val iron = resolved[0]
        assertEquals(listOf("mat_iron_ingot", "mat_iron_ingot_high"), iron.itemIds)
        assertEquals(0, iron.priorityOf("mat_iron_ingot"))
        assertEquals(1, iron.priorityOf("mat_iron_ingot_high"))
        assertEquals(-1, iron.priorityOf("mat_steel_ingot"))
        assertTrue(iron.contains("mat_iron_ingot"))
        assertFalse(iron.contains("mat_steel_ingot"))

        val anyMetal = resolved[2]
        assertEquals(
            listOf("mat_copper_ingot", "mat_iron_ingot", "mat_iron_ingot_high", "mat_steel_ingot"),
            anyMetal.itemIds
        )
    }

    @Test
    fun `resolveAll rejects missing item duplicate item blank display name and cycles`() {
        val knownItems = setOf("mat_iron_ingot", "mat_iron_ingot_high")

        assertFailsWith<IllegalStateException> {
            ItemClusterResolver.resolveAll(
                mapOf("c1" to RawItemClusterDefinition("c1", "铁锭", listOf("missing_item"), emptyList())),
                knownItems,
                { null },
                { null }
            )
        }
        assertFailsWith<IllegalStateException> {
            ItemClusterResolver.resolveAll(
                mapOf("c1" to RawItemClusterDefinition("c1", "铁锭", listOf("mat_iron_ingot", "mat_iron_ingot"), emptyList())),
                knownItems,
                { null },
                { null }
            )
        }
        assertFailsWith<IllegalStateException> {
            ItemClusterResolver.resolveAll(
                mapOf("c1" to RawItemClusterDefinition("c1", " ", listOf("mat_iron_ingot"), emptyList())),
                knownItems,
                { null },
                { null }
            )
        }
        assertFailsWith<IllegalStateException> {
            ItemClusterResolver.resolveAll(
                mapOf(
                    "a" to RawItemClusterDefinition("a", "A", listOf("mat_iron_ingot"), listOf("b")),
                    "b" to RawItemClusterDefinition("b", "B", emptyList(), listOf("a"))
                ),
                knownItems,
                { null },
                { null }
            )
        }
    }

    @Test
    fun `inventory ops count and deduct by cluster priority atomically with rollback`() {
        val cluster = DefaultItemCluster(
            id = "iron_ingot",
            displayName = "铁锭",
            orderedItemIds = listOf("mat_iron_ingot", "mat_iron_ingot_high"),
            itemLookup = { null },
            itemIdReader = { null }
        )
        val inventory = LinkedHashMap<String, Int>()
        inventory["mat_iron_ingot"] = 3
        inventory["mat_iron_ingot_high"] = 5

        assertEquals(8, ItemClusterInventoryOps.countTotal(cluster, inventory))
        assertEquals(
            linkedMapOf("mat_iron_ingot" to 3, "mat_iron_ingot_high" to 5),
            ItemClusterInventoryOps.countByMember(cluster, inventory)
        )

        // 总量不足时零扣除
        val insufficient = ItemClusterInventoryOps.executeTake(
            cluster = cluster,
            countsByItemId = inventory,
            amount = 9,
            taker = { _, _ -> throw AssertionError("Should not invoke taker when stock is insufficient") },
            restorer = { _, _ -> throw AssertionError("Should not invoke restorer") }
        )
        assertTrue(insufficient.isEmpty())

        // 总量充足时按优先级先扣普通再扣 HQ
        val deducted = ItemClusterInventoryOps.executeTake(
            cluster = cluster,
            countsByItemId = inventory,
            amount = 5,
            taker = { itemId, takeAmount ->
                val current = inventory[itemId] ?: 0
                if (current < takeAmount) {
                    false
                } else {
                    inventory[itemId] = current - takeAmount
                    true
                }
            },
            restorer = { itemId, restoreAmount ->
                inventory[itemId] = (inventory[itemId] ?: 0) + restoreAmount
            }
        )
        assertEquals(linkedMapOf("mat_iron_ingot" to 3, "mat_iron_ingot_high" to 2), deducted)
        assertEquals(0, inventory["mat_iron_ingot"])
        assertEquals(3, inventory["mat_iron_ingot_high"])

        // 第二个成员扣除失败时，回滚第一个已扣成员
        inventory["mat_iron_ingot"] = 2
        inventory["mat_iron_ingot_high"] = 4
        val rolledBack = ItemClusterInventoryOps.executeTake(
            cluster = cluster,
            countsByItemId = inventory,
            amount = 4,
            taker = { itemId, takeAmount ->
                if (itemId == "mat_iron_ingot_high") {
                    false
                } else {
                    inventory[itemId] = (inventory[itemId] ?: 0) - takeAmount
                    true
                }
            },
            restorer = { itemId, restoreAmount ->
                inventory[itemId] = (inventory[itemId] ?: 0) + restoreAmount
            }
        )
        assertTrue(rolledBack.isEmpty())
        assertEquals(2, inventory["mat_iron_ingot"])
        assertEquals(4, inventory["mat_iron_ingot_high"])
    }
}
