<script setup>
defineProps(['bindState', 'bindRedirectUri', 'isBind'])
</script>
<template>
  <div
    role="img"
    aria-label="模拟平台二维码"
    :data-state="bindState"
    :data-redirect="bindRedirectUri"
  >
    合成二维码夹具
  </div>
</template>
