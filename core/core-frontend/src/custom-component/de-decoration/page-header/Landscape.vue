<script setup lang="ts">
import { useId } from 'vue'

const scope = useId()
const id = (part: string) => scope + '-' + part
const paint = (part: string) => 'url(#' + id(part) + ')'
</script>

<template>
  <svg viewBox="0 0 800 150" preserveAspectRatio="none" aria-hidden="true">
    <defs>
      <linearGradient :id="id('mist')" x2=".2" y2=".93">
        <stop stop-color="currentColor" />
        <stop offset="1" stop-color="var(--mist)" />
      </linearGradient>
      <linearGradient :id="id('ridge')" x2="0" y2="1">
        <stop stop-color="currentColor" />
        <stop offset="1" stop-color="var(--ridge)" />
      </linearGradient>
      <linearGradient :id="id('forest')" x2=".6" y2=".3">
        <stop stop-color="var(--ridge)" />
        <stop offset="1" stop-color="currentColor" />
      </linearGradient>
    </defs>

    <path
      :fill="paint('mist')"
      d="M0 147L42 127 68 121 115 99 135 102 169 79 188 88 214 65 224 68 237 57 250 69 267 73 277 83 290 81 305 87 329 74 341 75 356 58 371 66 396 94 417 86 458 97 480 73 529 42 540 48 555 45 583 71 627 43 649 54 661 35 689 70 724 68 743 51 769 40 800 44V150H0Z"
      opacity=".57"
    />
    <path
      :fill="paint('ridge')"
      d="M60 150L114 135 152 126 192 118 233 99 257 103 275 96 294 83 324 92 344 83 372 103 389 110 413 103 446 78 469 65 498 76 506 88 527 90 538 85 561 77 593 103 616 97 627 84 655 64 710 102 746 66 781 87 800 61V150Z"
      opacity=".79"
    />
    <path
      fill="var(--mist)"
      d="M135 139Q211 120 250 126T400 113T524 110T712 102L800 147H126Z"
      opacity=".72"
    />
    <path
      :fill="paint('forest')"
      d="M5 152Q95 137 148 135T254 114L279 107 310 113 341 102 390 127 410 130Q467 120 509 95L540 83 587 94 629 101 702 104 800 69V152Z"
      opacity=".8"
    />
    <path
      fill="currentColor"
      d="M344 152L437 136 476 140 526 118 566 104 608 119 673 87 708 82 735 91 779 92 800 87V152Z"
      opacity=".6"
    />
    <g fill="none" stroke-width="1.1" stroke="#ffedb6">
      <path d="M160 144C240 127 263 117 313 123S424 139 480 114S538 90 566 103 650 134 800 92" />
      <path d="M351 150Q374 131 432 140T553 128T696 117T809 102" opacity=".64" />
    </g>
    <g fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round">
      <path d="M286 48q8 -3 11 3q3 -7 10 -7M303 35q7 -3 9 2q3 -5 8 -6M316 54q5 -2 8 2q3 -6 9 -6" />
    </g>
    <g fill="#fff" opacity=".68">
      <path
        d="M175 83Q236 80 300 83Q236 86 175 83M355 71Q445 67 473 71Q436 73 355 71M373 78Q403 74 450 78Q416 81 373 78"
      />
    </g>
  </svg>
</template>
