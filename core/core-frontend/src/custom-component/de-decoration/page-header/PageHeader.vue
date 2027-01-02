<script setup lang="ts">
import { computed } from 'vue'
import { illustrationTreatment } from '@/utils/backgroundStyleUtils'
import type { CommonBackground } from '@/components/visualization/component-background/Types'
import Landscape from './Landscape.vue'
import Skyline from './Skyline.vue'
import { headerInk } from './headerInk'
import type { PagePattern } from '@/api/visualization/authoringTypes'

interface PageHeader {
  propValue?: {
    title?: string
    pattern?: PagePattern
    intensity?: number
    caption?: string
    night?: boolean
    titleSize?: number
    block?: string
    shared?: boolean
    blendGround?: boolean
    icon?: string
    motion?: string
    motionPaused?: boolean
  }
  style?: { color0?: string; color1?: string }
  commonBackground?: CommonBackground
}

const props = defineProps<{ element: PageHeader }>()
const header = computed(() => props.element.propValue ?? {})
const image = computed(
  () =>
    props.element.commonBackground?.backgroundImageEnable &&
    props.element.commonBackground?.backgroundType === 'outerImage' &&
    !!props.element.commonBackground?.outerImage
)
// Support the native color picker without evaluating arbitrary CSS from an imported canvas.
const color = (value: string | undefined, fallback: string) =>
  typeof value === 'string' && /^(?:#[\da-f]{3,8}|rgba?\([\d.,%\s]+\))$/i.test(value)
    ? value
    : fallback
const percent = (value: number | undefined, low: number, high: number, fallback: number) =>
  (typeof value === 'number' && Number.isFinite(value)
    ? Math.max(low, Math.min(value, high))
    : fallback) / 100
const style = computed(() => {
  const night = header.value.night
  return {
    '--accent': color(props.element.style?.color0, night ? '#65f5e1' : '#047869'),
    ...(header.value.blendGround && {
      '--ground': color(
        props.element.commonBackground?.backgroundColor,
        night ? '#071931' : '#edf6ff'
      )
    }),
    '--heading': color(props.element.style?.color1, headerInk(night)),
    '--power': percent(header.value.intensity, 0, 100, 82),
    '--size': percent(header.value.titleSize, 40, 180, 100)
  }
})
</script>

<template>
  <div
    class="page-header-art"
    :style="style"
    :class="{
      night: header.night,
      photo: image,
      ribbon: header.block === 'ribbon',
      centered: header.block === 'centered',
      panorama: header.block === 'panorama',
      blended: header.blendGround && image,
      shared: header.shared === true,
      banner: illustrationTreatment(element.commonBackground) === 'banner'
    }"
  >
    <div v-if="!image" class="illustration" aria-hidden="true">
      <template v-if="header.pattern === 'landscape'">
        <div class="sun"></div>
        <Landscape class="range" />
      </template>
      <template v-else-if="header.pattern === 'city'">
        <svg class="network" viewBox="0 0 1000 120" fill="none" preserveAspectRatio="none">
          <path
            v-for="n in 5"
            :key="n"
            d="M130 122Q474 -30 862 90"
            stroke="currentColor"
            :opacity="0.3 / n"
            :transform="'translate(0,' + n * 6 + ')'"
            stroke-width=".6"
          />
          <path
            d="M340 104L430 54L480 90L565 38L630 60"
            stroke="currentColor"
            stroke-dasharray="2 4"
            opacity=".45"
          />
          <g fill="currentColor">
            <circle cx="430" cy="54" r="2" />
            <circle cx="565" cy="38" r="2" />
          </g>
        </svg>
        <Skyline class="city" />
      </template>
      <svg
        v-else-if="header.pattern === 'flow'"
        class="range"
        viewBox="0 0 900 140"
        preserveAspectRatio="none"
      >
        <path
          v-for="n in 24"
          :key="n"
          fill="none"
          :stroke="n > 17 ? '#44bdbe' : 'currentColor'"
          :stroke-width="n % 7 === 1 ? 2.6 : 1.3"
          :d="
            'M0 140C230 ' +
            (108 - n * 5) +
            ' 392 ' +
            (220 + n) +
            ' 540 ' +
            (116 - n * 3) +
            'S750 ' +
            (n * 8 - 130) +
            ' 910 80'
          "
          :opacity="0.24 + n * 0.022"
        />
      </svg>
      <svg
        v-else
        class="range"
        viewBox="0 0 900 140"
        preserveAspectRatio="xMaxYMid slice"
        fill="none"
      >
        <g v-for="n in 11" :key="n" :transform="'translate(' + n * 54 + ',0)'">
          <path d="M0 150L242 4L468 140" stroke="currentColor" :opacity="0.09 + n * 0.03" />
          <path
            d="M130 150L360 14L450 65L271 170Z"
            fill="currentColor"
            :opacity="n % 3 === 0 ? 0.16 : 0.04"
          />
        </g>
      </svg>
    </div>
    <div
      v-if="header.motion === 'glow' || header.motion === 'scan'"
      class="atmosphere"
      :class="{ scan: header.motion === 'scan', paused: header.motionPaused }"
      aria-hidden="true"
      data-html2canvas-ignore="true"
    ></div>
    <div class="heading">
      <svg
        v-if="header.icon !== 'none'"
        class="emblem"
        viewBox="0 0 44 44"
        aria-hidden="true"
        fill="currentColor"
      >
        <g v-if="header.icon === 'compass'">
          <circle cx="22" cy="22" r="19" fill="none" stroke="currentColor" stroke-width="3" />
          <path d="M32 10 26 26 11 33 17 17Z" />
          <circle cx="22" cy="22" r="2.5" fill="var(--ground)" />
        </g>
        <path
          v-else-if="header.icon === 'trend'"
          d="M3 34 15 21 22 27 39 9 M24 9H39V24"
          fill="none"
          stroke="currentColor"
          stroke-width="4"
          stroke-linejoin="round"
        />
        <g v-else>
          <path d="M4 34V17l8-5v22Zm13 0V9l8-5v30Z" />
          <path d="M30 34V19l8-5v20Z" opacity=".54" />
          <path d="M4 38h34" stroke="currentColor" stroke-width="2" opacity=".46" />
        </g>
      </svg>
      <div class="copy">
        <div class="headline" :title="header.title">{{ header.title }}</div>
        <div v-if="header.caption" class="caption" :title="header.caption">
          {{ header.caption }}
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped lang="less">
.page-header-art {
  --mist: #ecf8f3;
  --ridge: #b4ddd0;
  --ground: #f3faf8;
  --veil: rgba(243, 250, 248, 0.62);
  --wash: rgba(52, 146, 147, 0.12);

  width: 100%;
  height: 100%;
  position: relative;
  isolation: isolate;
  overflow: hidden;
  container-type: size;
  color: var(--accent);
  pointer-events: none;
  background: linear-gradient(104deg, var(--ground) 0%, transparent 92%);

  &.night {
    --mist: #284c60;
    --ridge: #21706c;
    --ground: #0c2440;
    --veil: rgba(12, 36, 64, 0.74);
    --wash: rgba(44, 142, 212, 0.18);
  }
  &.photo {
    background: none;

    &::before {
      content: '';
      position: absolute;
      inset: 0;
      background: var(--ground);
      opacity: calc(1 - var(--power));
    }
  }
}
.illustration {
  position: absolute;
  inset: 0;
  opacity: var(--power);
  background: linear-gradient(110deg, transparent 19%, var(--wash));
}
.range,
.city,
.network {
  position: absolute;
  bottom: 0;
  right: 0;
  width: 77%;
  height: 100%;
}
.sun {
  position: absolute;
  bottom: 42%;
  right: 34%;
  transform: translateX(50%);
  height: 38%;
  aspect-ratio: 1;
  border-radius: 50%;
  background-color: #ffb260;
  outline: 1px solid #edb769aa;
  outline-offset: 4cqh;
}
.network {
  width: 100%;
  background: radial-gradient(ellipse at 78% 91%, #147cba99, transparent 53%);
}
.city {
  width: min(70%, 496cqh);
  mask-image: linear-gradient(to right, transparent, #000 32%);
}
.heading {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  gap: min(1.4cqw, 20cqh);
  padding-inline: clamp(16px, 2.6cqw, 64px);
  background: linear-gradient(90deg, var(--ground), transparent 39%);
}
// On very wide dashboards the right-aligned 12:1 image ends inside the header.
// Extend the title's ground color across that seam.
@container (min-aspect-ratio: 12/1) {
  .banner .heading {
    background: linear-gradient(
      90deg,
      var(--ground) 0 calc(100% - 1160cqh),
      transparent max(39%, calc(100% - 950cqh))
    );
  }
}
.emblem {
  width: min(4cqw, 39cqh);
  flex-shrink: 0;
}
.copy {
  min-width: 0;
  max-width: 60%;
  text-align: left;
  color: var(--heading);
  text-shadow: 0 0 8px var(--ground);
}
.headline,
.caption {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.headline {
  font-size: clamp(12px, calc(min(3.4cqw, 31cqh) * var(--size)), 58cqh);
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: 0.055em;
}
.caption {
  font-size: clamp(11px, min(1.65cqw, 14cqh), 23px);
  font-weight: 500;
  letter-spacing: 0.1em;
  line-height: 1.3;
  margin-top: 5cqh;
  opacity: 0.8;
}

.panorama {
  --ground: #edf6ff;
  &.night {
    --ground: #071931;
  }
  // On the size container itself cqh refers to an outer container.
  // Resolve against this header so the fade always covers the start
  // of its right-aligned, proportional 4:1 illustration.
  &.blended::after {
    content: '';
    position: absolute;
    inset: 0;
    z-index: -1;
    background: linear-gradient(
      90deg,
      var(--ground) 0 max(34%, calc(100% - 388cqh)),
      transparent max(62%, calc(100% - 230cqh))
    );
  }
  .heading {
    background: linear-gradient(90deg, var(--ground) 22%, transparent 64%);
  }
  &.shared .heading {
    inset: 0 0 auto;
    height: 17%;
    gap: 0.72cqw;
    padding-inline: 3.1cqw;
    border-bottom: 1px solid rgba(139, 184, 218, 0.22);
    background: linear-gradient(90deg, var(--ground), transparent);
  }
  &.shared .headline {
    font-size: clamp(16px, calc(1.58cqw * var(--size)), 10cqh);
    letter-spacing: 0.1em;
  }
  &.shared .emblem {
    width: 2.3cqw;
  }
  &.shared .copy {
    display: flex;
    align-items: center;
    gap: 1.4cqw;
    max-width: 85%;
  }
  &.shared .caption {
    margin: 0;
    font-size: clamp(12px, 1.02cqw, 20px);
  }
}

.ribbon .heading {
  inset: 13% auto 13% 1.5%;
  width: 62%;
  padding-left: 1.45%;
  border-left: clamp(2px, 4cqh, 6px) solid var(--accent);
  background: linear-gradient(95deg, var(--ground) 12%, transparent);
  .copy {
    max-width: 87%;
  }
}
.centered .heading {
  justify-content: center;
  background: linear-gradient(
    90deg,
    var(--ground),
    var(--veil) 14%,
    var(--ground) 46% 54%,
    transparent 92%
  );
  .copy {
    text-align: center;
    max-width: 75%;
  }
}
.atmosphere {
  display: none;
}
// Only this decorative layer moves. Print and reduced-motion mode use a static illustration.
@media screen and (prefers-reduced-motion: no-preference) {
  .atmosphere {
    display: block;
    position: absolute;
    inset: 0;
    pointer-events: none;
    background: radial-gradient(ellipse at 75% 90%, var(--accent), transparent 40%);
    animation: illuminate 5s ease-in-out infinite alternate;
    &.scan {
      background: linear-gradient(112deg, transparent 45%, var(--accent) 49%, transparent 53%);
      animation: sweep 9s ease-in-out infinite;
    }
    &.paused {
      animation-play-state: paused;
    }
  }
}
@keyframes illuminate {
  from {
    opacity: 0.03;
  }
  to {
    opacity: 0.2;
  }
}
@keyframes sweep {
  0% {
    opacity: 0;
    transform: translateX(-25%);
  }
  26%,
  48% {
    opacity: 0.17;
  }
  72%,
  100% {
    opacity: 0;
    transform: translateX(62%);
  }
}
@container (max-width: 560px) {
  .emblem {
    display: none;
  }
  .copy {
    max-width: 78%;
  }
  .headline {
    font-size: clamp(12px, calc(min(5.2cqw, 33cqh) * var(--size)), 58cqh);
  }
  .heading {
    background: linear-gradient(90deg, var(--ground) 0 27%, transparent);
  }
}
@container (max-height: 52px) {
  .caption {
    display: none;
  }
}
</style>
