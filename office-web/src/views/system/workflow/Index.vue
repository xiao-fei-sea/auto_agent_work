<template>
  <div class="page-container">
    <el-card shadow="never">
      <h3 class="title">工作流配置</h3>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="流程定义由后端 classpath:/processes/ 下的 BPMN 文件自动部署，审批人默认为申请人所在部门负责人"
      />
      <el-table class="table" :data="rows" border>
        <el-table-column prop="key" label="流程 Key" width="180" />
        <el-table-column prop="name" label="流程名称" width="160" />
        <el-table-column prop="scene" label="适用场景" min-width="220" />
        <el-table-column prop="node" label="审批节点" width="160" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag type="success">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
      <div class="actions">
        <el-button type="primary" @click="router.push('/approval/mine')">发起审批</el-button>
      </div>
      <h4 class="sub-title">流程流转说明</h4>
      <el-steps :active="4" align-center>
        <el-step title="提交申请" description="填写标题与说明，生成审批单" />
        <el-step title="部门审批" description="当前审批人处理待办" />
        <el-step title="通过 / 驳回" description="写入审批意见与结果" />
        <el-step title="归档" description="审批记录可查，状态同步" />
      </el-steps>
    </el-card>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()

const rows = ref([
  {
    key: 'taskApproval',
    name: '任务审批',
    scene: '任务创建、调整与关键节点确认',
    node: '审批人审批',
    status: '已部署'
  },
  {
    key: 'leaveApproval',
    name: '请假审批',
    scene: '员工请假申请与部门审批',
    node: '部门负责人审批',
    status: '已部署'
  },
  {
    key: 'filePublishApproval',
    name: '文件发布审批',
    scene: '文件对外发布前的合规审核',
    node: '发布审批',
    status: '已部署'
  }
])
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.title {
  margin: 0 0 12px;
  font-size: 16px;
  color: #1f2937;
}

.table {
  margin-top: 12px;
}

.actions {
  margin: 12px 0;
}

.sub-title {
  margin: 16px 0 12px;
  font-size: 14px;
  color: #374151;
}
</style>
