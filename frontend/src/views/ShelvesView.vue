<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { ApiError, warehouseApi, type ShelfMutation } from '@/services/api'
import { useRealtimeStore } from '@/stores/realtime'
import type { InventoryItem, Shelf, Sku } from '@/types/warehouse'

const realtime = useRealtimeStore()
const selectedZone = ref('全部')
const selectedShelfId = ref(realtime.shelves[0]?.id ?? '')
const keyword = ref('')
const zones = ['全部', 'A 区', 'B 区', 'C 区', 'D 区']
const filtered = computed(() => realtime.shelves.filter((shelf) =>
  (selectedZone.value === '全部' || shelf.zone === selectedZone.value)
  && (!keyword.value || `${shelf.id}${shelf.name ?? ''}${shelf.zone}`.toLowerCase().includes(keyword.value.toLowerCase())),
))
const selectedShelf = computed(() => realtime.shelves.find((shelf) => shelf.id === selectedShelfId.value))
const zoneStats = computed(() => zones.slice(1).map((zone) => {
  const shelves = realtime.shelves.filter((shelf) => shelf.zone === zone)
  return {
    zone,
    average: shelves.length ? Math.round(shelves.reduce((sum, shelf) => sum + shelf.occupancy, 0) / shelves.length) : 0,
    sku: shelves.reduce((sum, shelf) => sum + shelf.skuCount, 0),
  }
}))
const isDemo = computed(() => realtime.connectionStatus === 'demo' || localStorage.getItem('storagepulse.token')?.startsWith('demo-'))

const shelfDialogOpen = ref(false)
const shelfDialogMode = ref<'create' | 'edit'>('create')
const shelfSaving = ref(false)
const shelfDeleting = ref(false)
const shelfFormRef = ref<FormInstance>()
const shelfForm = reactive<ShelfMutation>({ code: '', name: '', zoneCode: 'A', gridX: 4, gridY: 4, capacity: 100, enabled: true })
const shelfRules: FormRules<ShelfMutation> = {
  code: [{ required: true, message: '请输入货架编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入货架名称', trigger: 'blur' }],
  zoneCode: [{ required: true, message: '请输入分区编码', trigger: 'blur' }],
  gridX: [{ required: true, type: 'number', min: 0, max: 31, message: 'X 坐标范围为 0–31', trigger: 'change' }],
  gridY: [{ required: true, type: 'number', min: 0, max: 21, message: 'Y 坐标范围为 0–21', trigger: 'change' }],
  capacity: [{ required: true, type: 'number', min: 1, message: '容量至少为 1', trigger: 'change' }],
}

const inventoryDialogOpen = ref(false)
const inventoryLoading = ref(false)
const inventorySaving = ref(false)
const inventoryItems = ref<InventoryItem[]>([])
const inventoryForm = reactive({ skuId: '', quantity: 0 })
const demoInventory = new Map<string, InventoryItem[]>()
const demoSkus: Sku[] = Array.from({ length: 8 }, (_, index) => ({ id: String(index + 1), code: `SKU-${String(index + 1).padStart(3, '0')}`, name: `演示物料 ${String(index + 1).padStart(2, '0')}`, unit: '件' }))
const skuOptions = computed<Sku[]>(() => realtime.skus.length ? realtime.skus : isDemo.value ? demoSkus : [])
const inventoryTotal = computed(() => inventoryItems.value.reduce((sum, item) => sum + item.quantity, 0))

function zoneCode(zone: string) {
  return zone.replace(/\s*区$/, '').trim() || 'A'
}

function displayZone(code: string) {
  return /^[A-Z]$/i.test(code.trim()) ? `${code.trim().toUpperCase()} 区` : code.trim()
}

function showFailure(action: string, error: unknown) {
  const detail = error instanceof Error ? error.message : '未知错误'
  ElMessage.error(error instanceof ApiError && error.status === 409 ? `${action}失败：当前货架仍有关联任务、库存或预留量。${detail}` : `${action}失败：${detail}`)
}

function resetShelfForm(value?: Shelf) {
  Object.assign(shelfForm, value ? {
    code: value.id,
    name: value.name ?? `${value.id} 货架`,
    zoneCode: zoneCode(value.zone),
    gridX: Math.round(value.gridX ?? 0),
    gridY: Math.round(value.gridY ?? 0),
    capacity: Math.max(1, Math.round(value.capacity ?? 100)),
    enabled: value.enabled ?? true,
  } : { code: '', name: '', zoneCode: 'A', gridX: 4, gridY: 4, capacity: 100, enabled: true })
  shelfFormRef.value?.clearValidate()
}

function openCreateShelf() {
  shelfDialogMode.value = 'create'
  resetShelfForm()
  shelfDialogOpen.value = true
}

function openEditShelf() {
  if (!selectedShelf.value) return ElMessage.info('请先选择一个货架')
  shelfDialogMode.value = 'edit'
  resetShelfForm(selectedShelf.value)
  shelfDialogOpen.value = true
}

function localShelf(input: ShelfMutation, previous?: Shelf): Shelf {
  return {
    id: input.code,
    backendId: previous?.backendId,
    name: input.name,
    zone: displayZone(input.zoneCode),
    occupancy: previous?.occupancy ?? 0,
    status: previous?.status ?? 'normal',
    temperature: previous?.temperature ?? 22,
    skuCount: previous?.skuCount ?? 0,
    capacity: input.capacity,
    gridX: input.gridX,
    gridY: input.gridY,
    enabled: input.enabled,
  }
}

async function saveShelf() {
  try { await shelfFormRef.value?.validate() } catch { return }
  shelfSaving.value = true
  try {
    const input: ShelfMutation = { ...shelfForm, zoneCode: shelfForm.zoneCode.trim().toUpperCase() }
    if (shelfDialogMode.value === 'create') {
      if (isDemo.value) {
        if (realtime.shelves.some((item) => item.id === input.code)) throw new Error('货架编码已存在')
        realtime.shelves.push(localShelf(input))
      } else {
        await warehouseApi.shelves.create(input)
        await realtime.refreshSnapshot()
      }
      selectedShelfId.value = input.code
      ElMessage.success('货架已创建')
    } else if (selectedShelf.value) {
      const current = selectedShelf.value
      if (isDemo.value) {
        if (realtime.shelves.some((item) => item !== current && item.id === input.code)) throw new ApiError('货架编码已存在', 409)
        const previousCode = current.id
        const previousInventory = demoInventory.get(previousCode)
        Object.assign(current, localShelf(input, current))
        if (previousInventory && previousCode !== input.code) {
          demoInventory.delete(previousCode)
          demoInventory.set(input.code, previousInventory.map((item) => ({ ...item, shelfId: input.code })))
        }
      }
      else {
        await warehouseApi.shelves.update(current.backendId ?? current.id, input)
        await realtime.refreshSnapshot()
      }
      selectedShelfId.value = input.code
      ElMessage.success('货架信息已更新')
    }
    shelfDialogOpen.value = false
  } catch (error) {
    showFailure(shelfDialogMode.value === 'create' ? '创建' : '更新', error)
  } finally {
    shelfSaving.value = false
  }
}

async function deleteShelf() {
  const current = selectedShelf.value
  if (!current) return ElMessage.info('请先选择一个货架')
  try {
    await ElMessageBox.confirm(`确认删除 ${current.id}？请先将库存调整为 0；有关联任务时后端会拒绝。`, '删除货架', { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' })
  } catch { return }
  shelfDeleting.value = true
  try {
    if (isDemo.value && (demoInventory.get(current.id) ?? []).some((item) => item.quantity + item.reservedQuantity > 0)) throw new ApiError('货架仍有库存，不能删除', 409)
    if (!isDemo.value) await warehouseApi.shelves.remove(current.backendId ?? current.id)
    const index = realtime.shelves.findIndex((item) => item.id === current.id)
    if (index >= 0) realtime.shelves.splice(index, 1)
    demoInventory.delete(current.id)
    selectedShelfId.value = realtime.shelves[0]?.id ?? ''
    if (!isDemo.value) await realtime.refreshSnapshot()
    ElMessage.success('货架已删除')
  } catch (error) {
    showFailure('删除', error)
  } finally {
    shelfDeleting.value = false
  }
}

function normalizeInventory(value: InventoryItem): InventoryItem {
  return {
    id: String(value.id),
    shelfId: String(value.shelfId),
    skuId: String(value.skuId),
    quantity: Number(value.quantity) || 0,
    reservedQuantity: Number(value.reservedQuantity) || 0,
    updatedAt: value.updatedAt,
  }
}

async function loadInventory() {
  const current = selectedShelf.value
  if (!current) return
  inventoryLoading.value = true
  try {
    if (isDemo.value) {
      inventoryItems.value = structuredClone(demoInventory.get(current.id) ?? [])
    } else {
      const [items, skus] = await Promise.all([
        warehouseApi.shelves.inventory(current.backendId ?? current.id),
        realtime.skus.length ? Promise.resolve(null) : warehouseApi.skus.list(),
      ])
      inventoryItems.value = items.map(normalizeInventory)
      if (skus) realtime.skus = skus.map((sku) => ({ id: String(sku.id), code: sku.code, name: sku.name, category: sku.category, unit: sku.unit }))
    }
  } catch (error) {
    showFailure('读取库存', error)
  } finally {
    inventoryLoading.value = false
  }
}

async function openInventory() {
  if (!selectedShelf.value) return ElMessage.info('请先选择一个货架')
  inventoryForm.skuId = skuOptions.value[0]?.id ?? ''
  inventoryForm.quantity = 0
  inventoryDialogOpen.value = true
  await loadInventory()
}

async function saveInventory() {
  const current = selectedShelf.value
  if (!current || !inventoryForm.skuId) return ElMessage.warning('请选择 SKU')
  inventorySaving.value = true
  try {
    if (isDemo.value) {
      const next = structuredClone(demoInventory.get(current.id) ?? [])
      const index = next.findIndex((item) => item.skuId === inventoryForm.skuId)
      const item: InventoryItem = { id: index >= 0 ? next[index]!.id : `demo-${Date.now()}`, shelfId: current.id, skuId: inventoryForm.skuId, quantity: inventoryForm.quantity, reservedQuantity: index >= 0 ? next[index]!.reservedQuantity : 0, updatedAt: new Date().toISOString() }
      index >= 0 ? (next[index] = item) : next.push(item)
      demoInventory.set(current.id, next)
      inventoryItems.value = structuredClone(next)
      current.skuCount = next.filter((entry) => entry.quantity > 0).length
      current.occupancy = Math.min(100, Math.round(next.reduce((sum, entry) => sum + entry.quantity, 0) / Math.max(1, current.capacity ?? 100) * 100))
      current.status = current.occupancy > 92 ? 'full' : current.occupancy > 82 ? 'warning' : 'normal'
    } else {
      await warehouseApi.shelves.upsertInventory(current.backendId ?? current.id, { skuId: Number(inventoryForm.skuId), quantity: inventoryForm.quantity })
      await loadInventory()
      await realtime.refreshSnapshot()
    }
    ElMessage.success('库存数量已更新')
  } catch (error) {
    showFailure('更新库存', error)
  } finally {
    inventorySaving.value = false
  }
}

function skuLabel(id: string) {
  const sku = skuOptions.value.find((item) => item.id === id)
  return sku ? `${sku.code} · ${sku.name}` : `SKU #${id}`
}
</script>

<template>
  <div class="shelves-page page-stack">
    <section class="page-intro"><div><span>STORAGE MAP</span><h2>货架与库存管理</h2><p>用热力视图识别高占用区域，并直接维护货架坐标、容量和 SKU 库存。</p></div><div class="intro-actions"><el-button type="primary" @click="openCreateShelf">新增货架</el-button><div class="capacity"><span>全仓平均占用</span><strong>{{ realtime.averageOccupancy }}%</strong></div></div></section>
    <section class="zone-summary"><article v-for="item in zoneStats" :key="item.zone"><header><strong>{{ item.zone }}</strong><span>{{ item.sku }} SKU</span></header><div><i :style="{ width: `${item.average}%` }" /></div><footer><span>容量占用</span><b>{{ item.average }}%</b></footer></article></section>
    <section class="shelf-panel">
      <header><div class="zone-tabs"><button v-for="zone in zones" :key="zone" type="button" :class="{ active: selectedZone === zone }" @click="selectedZone = zone">{{ zone }}</button></div><div class="shelf-tools"><el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索编码、名称或分区" /><el-button :disabled="!selectedShelf" @click="openInventory">管理库存</el-button><el-button :disabled="!selectedShelf" @click="openEditShelf">编辑</el-button><el-button type="danger" plain :disabled="!selectedShelf" :loading="shelfDeleting" @click="deleteShelf">删除</el-button></div></header>
      <div class="selection-bar"><span v-if="selectedShelf">已选择 <strong>{{ selectedShelf.id }}</strong> · {{ selectedShelf.name }} · 坐标 {{ selectedShelf.gridX }}, {{ selectedShelf.gridY }}</span><span v-else>点击货架卡片进行管理</span><span class="heat-legend"><i class="low" />低<i class="medium" />中<i class="high" />高<i class="full" />已满</span></div>
      <div class="shelf-grid">
        <article v-for="shelf in filtered" :key="shelf.id" class="shelf-cell" :class="[`shelf-cell--${shelf.status}`, { selected: selectedShelfId === shelf.id, disabled: shelf.enabled === false }]" tabindex="0" @click="selectedShelfId = shelf.id" @keydown.enter="selectedShelfId = shelf.id" @dblclick="openInventory">
          <header><strong>{{ shelf.id }}</strong><span>{{ shelf.zone }}</span><i /></header>
          <div class="shelf-cell__gauge" :style="{ '--occupancy': `${shelf.occupancy}%` }"><span>{{ shelf.occupancy }}<small>%</small></span></div>
          <p>{{ shelf.name ?? `${shelf.id} 货架` }}</p>
          <dl><div><dt>SKU</dt><dd>{{ shelf.skuCount }}</dd></div><div><dt>容量</dt><dd>{{ shelf.capacity ?? 100 }}</dd></div></dl>
        </article>
        <el-empty v-if="!filtered.length" class="empty-shelves" description="没有匹配的货架" />
      </div>
    </section>

    <el-dialog v-model="shelfDialogOpen" :title="shelfDialogMode === 'create' ? '新增货架' : `编辑 ${selectedShelf?.id ?? ''}`" width="560px" destroy-on-close>
      <el-form ref="shelfFormRef" :model="shelfForm" :rules="shelfRules" label-position="top">
        <div class="shelf-form-grid">
          <el-form-item label="货架编码" prop="code"><el-input v-model="shelfForm.code" maxlength="32" placeholder="例如 A-07" /></el-form-item>
          <el-form-item label="货架名称" prop="name"><el-input v-model="shelfForm.name" maxlength="64" placeholder="例如 A 区高位货架 07" /></el-form-item>
          <el-form-item label="分区编码" prop="zoneCode"><el-input v-model="shelfForm.zoneCode" maxlength="16" placeholder="A" /></el-form-item>
          <el-form-item label="容量" prop="capacity"><el-input-number v-model="shelfForm.capacity" :min="1" :max="100000" /></el-form-item>
          <el-form-item label="网格 X" prop="gridX"><el-input-number v-model="shelfForm.gridX" :min="0" :max="31" /></el-form-item>
          <el-form-item label="网格 Y" prop="gridY"><el-input-number v-model="shelfForm.gridY" :min="0" :max="21" /></el-form-item>
          <el-form-item label="参与调度"><el-switch v-model="shelfForm.enabled" inline-prompt active-text="启用" inactive-text="停用" /></el-form-item>
        </div>
      </el-form>
      <template #footer><el-button @click="shelfDialogOpen = false">取消</el-button><el-button type="primary" :loading="shelfSaving" @click="saveShelf">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="inventoryDialogOpen" :title="`${selectedShelf?.id ?? ''} 库存管理`" width="680px">
      <el-alert title="库存接口采用货架 + SKU 幂等更新；数量设为 0 即清空现有库存。预留量由任务调度维护，不能手工减少。" type="info" :closable="false" show-icon />
      <div class="inventory-editor">
        <el-select v-model="inventoryForm.skuId" filterable placeholder="选择 SKU"><el-option v-for="sku in skuOptions" :key="sku.id" :label="`${sku.code} · ${sku.name}`" :value="sku.id" /></el-select>
        <el-input-number v-model="inventoryForm.quantity" :min="0" :max="100000" />
        <el-button type="primary" :disabled="!inventoryForm.skuId" :loading="inventorySaving" @click="saveInventory">更新数量</el-button>
      </div>
      <el-table v-loading="inventoryLoading" :data="inventoryItems" empty-text="该货架暂无库存">
        <el-table-column label="SKU" min-width="220"><template #default="scope">{{ skuLabel(scope.row.skuId) }}</template></el-table-column>
        <el-table-column prop="quantity" label="现有数量" width="110" />
        <el-table-column prop="reservedQuantity" label="任务预留" width="110" />
        <el-table-column label="可用数量" width="110"><template #default="scope">{{ Math.max(0, scope.row.quantity - scope.row.reservedQuantity) }}</template></el-table-column>
        <el-table-column label="操作" width="90"><template #default="scope"><el-button link type="primary" @click="inventoryForm.skuId = scope.row.skuId; inventoryForm.quantity = scope.row.quantity">编辑</el-button></template></el-table-column>
      </el-table>
      <template #footer><span class="inventory-total">库存合计 {{ inventoryTotal }}</span><el-button @click="inventoryDialogOpen = false">完成</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.capacity { display: grid; gap: 6px; padding: 13px 17px; border: 1px solid var(--line); border-radius: 10px; background: var(--panel); }.capacity span { color: var(--ink-muted); font-size: 9px; }.capacity strong { color: var(--cyan-700); font: 700 21px/1 var(--font-display); }
.zone-summary { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }.zone-summary article { padding: 17px; border: 1px solid var(--line); border-radius: 12px; background: var(--panel); box-shadow: var(--shadow-card); }.zone-summary header, .zone-summary footer { display: flex; justify-content: space-between; align-items: center; }.zone-summary header strong { font: 650 13px/1 var(--font-display); }.zone-summary header span, .zone-summary footer { color: var(--ink-muted); font-size: 9px; }.zone-summary article > div { height: 6px; margin: 20px 0 9px; overflow: hidden; border-radius: 4px; background: #e5eceb; }.zone-summary article > div i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #2bc5d9, #e9a34f); }.zone-summary footer b { color: var(--ink); }
.shelf-panel { padding-bottom: 20px; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }.shelf-panel > header { display: flex; justify-content: space-between; align-items: center; padding: 14px 18px; border-bottom: 1px solid var(--line); }.shelf-panel > header :deep(.el-input) { width: 200px; }.zone-tabs { display: flex; gap: 5px; }.zone-tabs button { padding: 8px 14px; color: var(--ink-muted); border: 0; border-radius: 7px; background: transparent; font-size: 10px; cursor: pointer; }.zone-tabs button.active { color: #f1fcff; background: #183c46; }
.heat-legend { display: flex; justify-content: flex-end; align-items: center; gap: 6px; padding: 14px 20px 0; color: var(--ink-faint); font-size: 8px; }.heat-legend i { width: 12px; height: 6px; margin-left: 5px; border-radius: 2px; }.heat-legend .low { background: #2cbcd2; }.heat-legend .medium { background: #79b77c; }.heat-legend .high { background: #f0aa51; }.heat-legend .full { background: #e3616c; }
.shelf-grid { display: grid; grid-template-columns: repeat(6, 1fr); gap: 10px; padding: 15px 20px; }.shelf-cell { --cell-color: #22b9d0; padding: 13px; border: 1px solid var(--line); border-radius: 10px; background: var(--panel-soft); }.shelf-cell--warning { --cell-color: #efa34e; }.shelf-cell--full { --cell-color: #e2606c; }.shelf-cell header { display: flex; justify-content: space-between; align-items: center; }.shelf-cell header strong { font: 650 10px/1 var(--font-display); }.shelf-cell header i { width: 6px; height: 6px; border-radius: 50%; background: var(--cell-color); box-shadow: 0 0 7px var(--cell-color); }.shelf-cell__gauge { display: grid; place-items: end center; height: 70px; margin: 12px 0; border-radius: 6px; background: linear-gradient(to top, color-mix(in srgb, var(--cell-color) 72%, white) var(--occupancy), #e9efed var(--occupancy)); }.shelf-cell__gauge span { margin-bottom: 7px; padding: 3px 5px; color: #17343c; border-radius: 4px; background: rgba(255,255,255,.7); font: 700 13px/1 var(--font-display); }.shelf-cell__gauge small { font-size: 7px; }.shelf-cell dl { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin: 0; }.shelf-cell dl div { display: grid; gap: 3px; }.shelf-cell dt { color: var(--ink-faint); font-size: 7px; }.shelf-cell dd { margin: 0; color: var(--ink-muted); font-size: 8px; }
.shelf-tools { display: flex; align-items: center; gap: 7px; }.shelf-tools :deep(.el-input) { width: 230px; }.selection-bar { display: flex; justify-content: space-between; align-items: center; min-height: 43px; padding: 10px 20px 0; color: var(--ink-muted); font-size: 9px; }.selection-bar strong { color: var(--cyan-700); }.selection-bar .heat-legend { padding: 0; }.shelf-cell { cursor: pointer; outline: none; transition: transform .18s ease, border-color .18s ease, box-shadow .18s ease; }.shelf-cell:hover, .shelf-cell:focus-visible { transform: translateY(-2px); border-color: #86bec8; }.shelf-cell.selected { border-color: #38abc0; box-shadow: 0 0 0 2px rgba(48, 173, 194, .13); }.shelf-cell.disabled { opacity: .55; }.shelf-cell header span { margin-left: auto; margin-right: 7px; color: var(--ink-faint); font-size: 7px; }.shelf-cell > p { min-height: 22px; margin: -4px 0 9px; overflow: hidden; color: var(--ink-muted); font-size: 8px; line-height: 1.35; }.empty-shelves { grid-column: 1 / -1; }.shelf-form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }.shelf-form-grid :deep(.el-input-number) { width: 100%; }.inventory-editor { display: grid; grid-template-columns: minmax(0, 1fr) 150px auto; gap: 10px; margin: 18px 0; }.inventory-editor :deep(.el-input-number) { width: 100%; }.inventory-total { float: left; color: var(--ink-muted); font-size: 11px; }
@media (max-width: 1150px) { .shelf-grid { grid-template-columns: repeat(4, 1fr); }.shelf-panel > header { align-items: stretch; flex-direction: column; gap: 10px; }.shelf-tools :deep(.el-input) { flex: 1; width: auto; } }
@media (max-width: 750px) { .zone-summary { grid-template-columns: 1fr 1fr; }.shelf-grid { grid-template-columns: repeat(2, 1fr); }.shelf-panel > header { align-items: stretch; flex-direction: column; gap: 10px; }.shelf-panel > header :deep(.el-input) { width: 100%; } }
</style>
