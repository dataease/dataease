<script setup lang="ts">
defineProps<{ label: string }>()
</script>

<template>
  <span class="ai-thinking-indicator" role="status" aria-atomic="true">
    <span>{{ label }}</span>
    <span class="thinking-dots" aria-hidden="true"><i /><i /><i /></span>
  </span>
</template>

<style scoped>
.ai-thinking-indicator {
  display: inline-flex;
  align-items: center;
  gap: 0.35em;
  max-width: 100%;
}

.thinking-dots {
  display: inline-flex;
  flex: none;
  align-items: center;
  gap: 3px;
  color: var(--accent, var(--ed-color-primary, #3370ff));
}

.thinking-dots i {
  width: 4px;
  height: 4px;
  background: currentcolor;
  border-radius: 50%;
  animation: thinking-pulse 1.35s ease-in-out infinite both;
}

.thinking-dots i:nth-child(2) {
  animation-delay: 150ms;
}

.thinking-dots i:nth-child(3) {
  animation-delay: 300ms;
}

@keyframes thinking-pulse {
  0%,
  60%,
  100% {
    opacity: 0.45;
    transform: translateY(0);
  }

  30% {
    opacity: 1;
    transform: translateY(-2px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .thinking-dots i {
    animation: none;
  }
}
</style>
