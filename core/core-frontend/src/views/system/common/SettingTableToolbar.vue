<script lang="ts" setup>
import { ElCol, ElRow } from 'element-plus-secondary'
</script>

<template>
  <el-row class="setting-table-toolbar">
    <el-col :span="12">
      <slot name="actions" />
    </el-col>
    <el-col :span="12" class="setting-table-toolbar__filters">
      <slot name="filters" />
    </el-col>
  </el-row>
</template>

<style lang="less" scoped>
.setting-table-toolbar__filters {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  text-align: right;

  :deep(.ed-input) {
    width: 300px;
  }
}
</style>
