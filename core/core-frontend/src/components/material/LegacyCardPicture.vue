<script setup lang="ts">
import { computed } from 'vue'
import { previousCardIcon } from '@/components/material/cardPictures'

// Read-only compatibility for old documents without a selectable material library.
const props = defineProps<{ name?: string | null }>()
const icon = computed(() => previousCardIcon(props.name?.slice(5) ?? ''))
</script>

<template>
  <div class="page-accent" aria-hidden="true">
    <template v-if="icon">
      <svg class="medallion" viewBox="0 0 48 48" fill="none">
        <rect x="1" y="1" width="46" height="46" rx="15" fill="currentColor" opacity=".095" />
        <path
          transform="translate(12,12)"
          :d="icon"
          stroke="currentColor"
          stroke-width="1.8"
          stroke-linejoin="round"
          stroke-linecap="round"
        />
      </svg>
      <svg
        viewBox="0 0 174 100"
        class="contours"
        preserveAspectRatio="none"
        fill="none"
        stroke="currentColor"
      >
        <path
          v-for="n in 10"
          :key="n"
          :opacity="0.12 - n * 0.006"
          :transform="'translate(0,' + (n * 5 - 28) + ')'"
          d="M-12 132Q30 60 86 74T195 -12"
        />
      </svg>
    </template>
    <template v-else-if="name === 'page_frame'">
      <div class="rim"></div>
      <svg class="tick" width="82" height="18" viewBox="0 0 82 18" fill="currentColor">
        <path d="M0 8H45L53 0H58L48 10H0Z" opacity=".28" />
        <path d="M55 10L65 0H70L60 10ZM68 10L78 0H82L72 10Z" opacity=".65" />
      </svg>
    </template>
    <div v-else-if="name === 'page_line'" class="tab"></div>
  </div>
</template>

<style scoped lang="less">
.page-accent {
  position: absolute;
  inset: 0;
  overflow: hidden;
  border-radius: inherit;
  container-type: size;
  pointer-events: none;
  user-select: none;
}
.rim {
  position: absolute;
  inset: 0;
  border-radius: inherit;
  box-shadow: inset 0 0 0 1px currentColor;
  opacity: 0.18;
}
.tick {
  position: absolute;
  top: 0;
  right: 6%;
}
.tab {
  position: absolute;
  left: 0;
  top: 15px;
  width: 4px;
  height: 19px;
  border-radius: 0 3px 3px 0;
  background-color: currentColor;
  opacity: 0.8;
}
.medallion {
  position: absolute;
  top: 50%;
  left: 6%;
  width: min(13cqw, 50cqh, 68px);
  transform: translateY(-50%);
}
.contours {
  position: absolute;
  right: 0;
  bottom: 0;
  width: 29%;
  height: 90%;
}
@container (max-width: 270px) {
  .medallion,
  .contours {
    display: none;
  }
}
</style>
