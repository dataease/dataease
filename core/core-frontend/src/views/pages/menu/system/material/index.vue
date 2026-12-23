<script setup lang="ts">
import { useAppStoreWithOut } from '@/store/modules/app'
import MaterialPanel from './MaterialPanel.vue'

const appStore = useAppStoreWithOut()
</script>

<template>
  <MaterialPanel v-if="appStore.getXpackValid" />
</template>
