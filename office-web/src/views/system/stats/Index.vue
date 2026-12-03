<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <span class="page-title">数据分析</span>
        <el-select v-model="trendDays" style="width: 130px" @change="loadTrend">
          <el-option label="最近 7 天" :value="7" />
          <el-option label="最近 14 天" :value="14" />
          <el-option label="最近 30 天" :value="30" />
        </el-select>
        <el-button @click="loadAll">刷新</el-button>
      </div>

      <!-- 8 项核心指标 -->
      <div v-loading="loading" class="metric-grid">
        <div v-for="item in metrics" :key="item.label" class="metric-card">
          <div class="metric-label">{{ item.label }}</div>
          <div class="metric-value">{{ item.value }}</div>
          <div class="metric-unit">{{ item.unit }}</div>
        </div>
      </div>

      <div class="chart-grid">
        <div class="chart-card">
          <div class="chart-title">任务状态分布</div>
          <div ref="statusChart" class="chart"></div>
        </div>
        <div class="chart-card">
          <div class="chart-title">任务优先级分布</div>
          <div ref="priorityChart" class="chart"></div>
        </div>
        <div class="chart-card">
          <div class="chart-title">部门任务量 Top5</div>
          <div ref="deptChart" class="chart"></div>
        </div>
        <div class="chart-card">
          <div class="chart-title">Agent 执行成功率</div>
          <div ref="agentChart" class="chart"></div>
        </div>
        <div class="chart-card wide">
          <div class="chart-title">任务与 Agent 执行趋势</div>
          <div ref="trendChart" class="chart"></div>
        </div>
        <div class="chart-card wide">
          <div class="chart-title">工具调用 Top10</div>
          <div ref="toolChart" class="chart"></div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref, nextTick } from 'vue'
import * as echarts from 'echarts'

import { getAgentStats, getOverviewStats, getTaskStats, getTrendStats } from '../../../api/stats'

const loading = ref(false)
const trendDays = ref(7)
const metrics = reactive([
  { label: '用户总数', value: '-', unit: '人' },
  { label: '任务总量', value: '-', unit: '个' },
  { label: '任务完成率', value: '-', unit: '%' },
  { label: '任务逾期率', value: '-', unit: '%' },
  { label: 'Agent 执行数', value: '-', unit: '次' },
  { label: '执行成功率', value: '-', unit: '%' },
  { label: '工具调用次数', value: '-', unit: '次' },
  { label: '平均执行耗时', value: '-', unit: 'ms' }
])

const statusChart = ref()
const priorityChart = ref()
const deptChart = ref()
const agentChart = ref()
const trendChart = ref()
const toolChart = ref()
const charts = {}

function ensureChart(key, el) {
  if (!el) {
    return null
  }
  if (!charts[key]) {
    charts[key] = echarts.init(el)
  }
  return charts[key]
}

function resizeAll() {
  Object.values(charts).forEach((chart) => chart.resize())
}

async function loadOverview() {
  const res = await getOverviewStats()
  const data = res.data || {}
  metrics[0].value = data.userCount ?? 0
  metrics[1].value = data.taskTotal ?? 0
  metrics[2].value = data.taskDoneRate ?? 0
  metrics[3].value = data.taskOverdueRate ?? 0
  metrics[4].value = data.agentExecutionCount ?? 0
  metrics[5].value = data.agentSuccessRate ?? 0
  metrics[6].value = data.toolCallCount ?? 0
  metrics[7].value = data.avgExecutionDuration ?? 0
}

async function loadTask() {
  const res = await getTaskStats()
  const data = res.data || {}
  await nextTick()

  ensureChart('status', statusChart.value)?.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [
      {
        type: 'pie',
        radius: ['42%', '68%'],
        data: (data.statusCounts || []).map((item) => ({ name: item.name, value: item.value }))
      }
    ]
  })

  ensureChart('priority', priorityChart.value)?.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [
      {
        type: 'pie',
        radius: '62%',
        data: (data.priorityCounts || []).map((item) => ({ name: item.name, value: item.value }))
      }
    ]
  })

  ensureChart('dept', deptChart.value)?.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 70, right: 20, top: 20, bottom: 30 },
    xAxis: { type: 'value' },
    yAxis: { type: 'category', data: (data.deptTop || []).map((item) => item.name).reverse() },
    series: [
      {
        type: 'bar',
        barWidth: 16,
        itemStyle: { color: '#409eff', borderRadius: [0, 4, 4, 0] },
        data: (data.deptTop || []).map((item) => item.value).reverse()
      }
    ]
  })
}

async function loadAgent() {
  const res = await getAgentStats()
  const data = res.data || {}
  await nextTick()

  const agentTypes = data.agentTypes || []
  ensureChart('agent', agentChart.value)?.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 45, right: 20, top: 20, bottom: 30 },
    xAxis: { type: 'category', data: agentTypes.map((item) => item.agentType) },
    yAxis: { type: 'value', max: 100, axisLabel: { formatter: '{value}%' } },
    series: [
      {
        type: 'bar',
        barWidth: 28,
        itemStyle: { color: '#67c23a', borderRadius: [4, 4, 0, 0] },
        label: { show: true, position: 'top', formatter: '{c}%' },
        data: agentTypes.map((item) => item.successRate)
      }
    ]
  })

  const toolTop = data.toolTop || []
  ensureChart('tool', toolChart.value)?.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 110, right: 30, top: 20, bottom: 30 },
    xAxis: { type: 'value' },
    yAxis: { type: 'category', data: toolTop.map((item) => item.toolName).reverse() },
    series: [
      {
        type: 'bar',
        barWidth: 14,
        itemStyle: { color: '#e6a23c', borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right' },
        data: toolTop.map((item) => item.callCount).reverse()
      }
    ]
  })
}

async function loadTrend() {
  const res = await getTrendStats(trendDays.value)
  const points = res.data?.points || []
  await nextTick()
  ensureChart('trend', trendChart.value)?.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0, data: ['任务新增', '任务完成', 'Agent 执行'] },
    grid: { left: 45, right: 20, top: 40, bottom: 30 },
    xAxis: { type: 'category', data: points.map((item) => item.date) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: '任务新增',
        type: 'line',
        smooth: true,
        itemStyle: { color: '#409eff' },
        data: points.map((item) => item.taskCreated)
      },
      {
        name: '任务完成',
        type: 'line',
        smooth: true,
        itemStyle: { color: '#67c23a' },
        data: points.map((item) => item.taskDone)
      },
      {
        name: 'Agent 执行',
        type: 'line',
        smooth: true,
        itemStyle: { color: '#e6a23c' },
        data: points.map((item) => item.agentExecutions)
      }
    ]
  })
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadOverview(), loadTask(), loadAgent(), loadTrend()])
  } catch (e) {
    // 请求拦截器已统一提示
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadAll()
  window.addEventListener('resize', resizeAll)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeAll)
  Object.values(charts).forEach((chart) => chart.dispose())
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.page-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
  margin-right: auto;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.metric-card {
  padding: 14px 16px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fafcff;
}

.metric-label {
  font-size: 12px;
  color: #909399;
}

.metric-value {
  margin-top: 6px;
  font-size: 24px;
  font-weight: 600;
  color: #303133;
}

.metric-unit {
  margin-top: 2px;
  font-size: 12px;
  color: #c0c4cc;
}

.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-top: 14px;
}

.chart-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 12px;
}

.chart-card.wide {
  grid-column: span 2;
}

.chart-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 8px;
}

.chart {
  height: 280px;
}
</style>
