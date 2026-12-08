# Zaphkiel 业务物品簇（`ItemCluster`）设计方案

> 状态：已评审定稿（等待实施）。日期：2026-12-08。
> 适用仓库：`zaphkiel`（`project/common`、`project/common-impl`）。

## 1. 背景与定位

在全服「一品质对应一个独立物品 ID」的数据规范下，同一种材料或道具的不同品质变体（例如普通铁锭 `mat_iron_ingot`、高品质铁锭 `mat_iron_ingot_high`）或同一业务可互替物品集合（例如“任意金属锭”），会被锻造（`HaiderCore/module-forge`）、任务（`QuestsEngine`）、图鉴（`module-compendium`）、加工台与订单等多个系统反复依赖。

Zaphkiel 现有的 `Group`（`ink.ptms.zaphkiel.api.Group` / `DefaultGroup`）仅用于按目录结构组织 `/zap list` 菜单分页，不具备业务替换与优先级消费语义。因此本方案在 Zaphkiel 底层新增独立的 **业务物品簇（`ItemCluster`）** 概念：

- 区别于目录展示 `Group`，不破坏任何既有 `Group` 配置与 API；
- 以**有序物品 ID 列表**定义组内消费优先级，排在前面的成员优先扣除；
- 由 Zaphkiel 统一加载、校验并暴露只读查询与按优先级扣减 API，供全服插件复用。

---

## 2. 配置目录与 YAML 格式

配置文件位于 `plugins/Zaphkiel/cluster/` 目录（支持子目录递归加载 `.yml` 文件，与 `item/`、`display/` 平级）。每个文件可声明多个物品簇，**仅采用按 `items` 列表先后顺序决定优先级的简洁写法**：

```yaml
# plugins/Zaphkiel/cluster/forge-materials.yml

iron_ingot:
  display-name: 铁锭
  items:
    - mat_iron_ingot        # 优先级 0（最先扣除）
    - mat_iron_ingot_high   # 优先级 1

leather:
  display-name: 熟皮
  items:
    - mat_leather
    - mat_leather_high

# 可选：嵌套引用其他物品簇，按 clusters 声明顺序展开并去重保序
any_metal_ingot:
  display-name: 任意金属锭
  clusters:
    - iron_ingot
    - steel_ingot
```

### 字段规则

| 字段 | 必填 | 类型 | 说明 |
| --- | :---: | --- | --- |
| `<clusterId>` | 是 | `String` | 顶层配置键，全局唯一（跨文件不可重复），建议小写字母、数字与下划线/短横线。 |
| `display-name` | 是 | `String` | 非空展示名，供 UI、日志与提示文案使用。 |
| `items` | 条件必填 | `List<String>` | 直接包含的 Zaphkiel 物品 ID 列表，按书写顺序决定消费优先级。与 `clusters` 至少配置其一。 |
| `clusters` | 可选 | `List<String>` | 引用的子物品簇 ID 列表，展开顺序位于本簇 `items` 之后（先展开 `items`，再依次展开 `clusters`）。 |

---

## 3. 加载时序与严格校验

在 `DefaultItemLoader.reloadItem()` 流程中：

1. 先按既有流程完成 `itemManager.clearItem()`、模型加载与全部 `item/` 物品加载；
2. 紧接着执行 `reloadCluster()`，加载并校验 `folderCluster`（`plugins/Zaphkiel/cluster/`）下所有 `.yml`；
3. 若 `folderCluster` 目录不存在，保持空簇表正常启动（不强制生成示例脏数据）；
4. 全部校验通过后注册到 `DefaultItemManager`，再触发 `PluginReloadEvent.Item().call()`，确保监听 Zaphkiel 重载的下游插件（如 `HaiderCore`）可立即读取最新 `ItemCluster`。

### 加载期校验规则（违规直接抛出异常，不做静默跳过）

1. **簇 ID 唯一**：不同文件或同文件内重复声明相同 `<clusterId>` 时报错。
2. **展示名非空**：`display-name` 缺失或为空白时报错。
3. **非空成员**：`items` 与 `clusters` 同时为空时报错。
4. **物品存在性**：`items` 中任一物品 ID 在 `registeredItem` 中不存在时报错。
5. **同簇直接成员去重**：同一簇的 `items` 中出现重复物品 ID 时报错。
6. **嵌套簇存在性与防环**：`clusters` 引用的子簇不存在，或存在直接/间接循环引用时报错（DFS 环检测）。
7. **展开顺序与反向索引**：按「本簇 `items` → 各子簇已展开 `itemIds`」去重保序生成最终不可变 `itemIds: List<String>`，同时构建 `itemId -> List<ItemCluster>` 反向索引。

---

## 4. API 设计

### 4.1 公共接口（`project/common`）

新增 `ink.ptms.zaphkiel.api.ItemCluster`：

```kotlin
interface ItemCluster {

    /** 物品簇唯一 ID。 */
    val id: String

    /** 展示名称。 */
    val displayName: String

    /** 已展开的有序 Zaphkiel 物品 ID 列表（索引越小优先级越高）。 */
    val itemIds: List<String>

    /** 对应已展开的有序 Zaphkiel Item 列表。 */
    fun getItems(): List<Item>

    /** 判断指定物品 ID 是否属于当前物品簇。 */
    fun contains(itemId: String): Boolean

    /** 判断 Bukkit ItemStack 是否属于当前物品簇。 */
    fun matches(itemStack: ItemStack?): Boolean

    /** 查询指定物品 ID 在当前物品簇中的优先级索引（0 起），不属于时返回 -1。 */
    fun priorityOf(itemId: String): Int
}
```

### 4.2 `ItemManager` 扩展（`project/common` + `DefaultItemManager`）

在 `ink.ptms.zaphkiel.api.ItemManager` 增量补充以下方法（不破坏现有方法签名）：

```kotlin
/** 按 ID 查询物品簇。 */
fun getCluster(id: String): ItemCluster?

/** 获取全部已注册物品簇映射（只读视图）。 */
fun getClusterMap(): Map<String, ItemCluster>

/** 反查指定物品 ID 所属的全部物品簇。 */
fun getClustersByItem(itemId: String): List<ItemCluster>

/** 注册物品簇。 */
fun registerCluster(cluster: ItemCluster)

/** 注销物品簇。 */
fun unregisterCluster(cluster: ItemCluster)

/** 统计玩家背包中命中指定物品簇的物品总数量。 */
fun countCluster(player: Player, id: String): Int

/** 按物品簇优先级顺序统计玩家背包中各成员物品的持有数量。 */
fun countClusterByMember(player: Player, id: String): Map<String, Int>

/**
 * 按物品簇优先级顺序从玩家背包扣除指定总数量。
 *
 * 先整体校验背包总量足够后再执行扣减，避免总量不足时出现半扣；
 * 返回实际扣除的 `itemId -> 扣除数量` 有序映射（仅包含实扣 > 0 的成员），
 * 总量不足或簇不存在时返回空映射且不修改背包。
 */
fun takeCluster(player: Player, id: String, amount: Int): Map<String, Int>
```

### 4.3 `takeCluster` 原子扣减规则

1. 若 `amount <= 0` 或目标 `cluster` 不存在，直接返回 `emptyMap()`。
2. 先调用 `countClusterByMember(player, id)` 统计玩家背包中各成员持有量；若汇总总量 `< amount`，立即返回 `emptyMap()`（零扣除）。
3. 按 `cluster.itemIds` 顺序计算每个 `itemId` 需扣除的数量 `need`，依次调用对应 `Item.takeItem(player, need)`，并记录实际扣除的 `LinkedHashMap<String, Int>` 返回给调用方，供业务层（如 Forge）做日志审计、HQ 占比计算或失败回滚退料。

---

## 5. 变更文件清单与测试计划

### 变更清单

| 模块 | 变更类型 | 文件 |
| --- | --- | --- |
| `project/common` | 新增 | `ink/ptms/zaphkiel/api/ItemCluster.kt` |
| `project/common` | 修改 | `ink/ptms/zaphkiel/api/ItemManager.kt` |
| `project/common-impl` | 新增 | `ink/ptms/zaphkiel/impl/item/DefaultItemCluster.kt` |
| `project/common-impl` | 修改 | `ink/ptms/zaphkiel/impl/DefaultItemManager.kt`、`ink/ptms/zaphkiel/impl/DefaultItemLoader.kt` |

### 验证计划

1. **配置加载与校验测试**：验证多文件/子目录加载、`items` 顺序保序、嵌套 `clusters` 展开与去重；验证重名 ID、空展示名、缺失物品 ID、重复直接成员、缺失子簇与循环引用均抛出显式异常。
2. **反向索引与重载清理测试**：验证 `getClustersByItem` 返回归属列表，验证 `reloadItem()` 清理旧簇与旧反向索引不残留。
3. **优先级统计与扣减测试**：验证 `countCluster` / `countClusterByMember` 准确汇总；验证 `takeCluster` 按列表顺序先扣普通后扣高品并返回精确 `itemId -> amount`；验证总量不足时严格零扣除。
