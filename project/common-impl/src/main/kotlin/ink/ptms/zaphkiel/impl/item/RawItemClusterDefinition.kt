package ink.ptms.zaphkiel.impl.item

/**
 * 尚未展开子簇引用的原始业务物品簇配置定义。
 *
 * @property id 物品簇唯一 ID。
 * @property displayName 物品簇展示名。
 * @property items 直接声明的 Zaphkiel 物品 ID 列表。
 * @property clusters 嵌套引用的子物品簇 ID 列表。
 */
data class RawItemClusterDefinition(
    val id: String,
    val displayName: String,
    val items: List<String>,
    val clusters: List<String>
)
